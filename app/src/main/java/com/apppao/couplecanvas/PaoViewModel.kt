package com.apppao.couplecanvas

import android.app.Application
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.ContextCompat
import com.apppao.couplecanvas.data.DrawingRepository
import com.apppao.couplecanvas.data.DefaultTitleMessages
import com.apppao.couplecanvas.data.GallerySaver
import com.apppao.couplecanvas.data.HistoryRepository
import com.apppao.couplecanvas.data.WallpaperCrop
import com.apppao.couplecanvas.data.notifyDrawingUpdated
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.HistoryRecord
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.TitleMessage
import com.apppao.couplecanvas.model.isContent
import com.apppao.couplecanvas.model.isDayMarker
import com.apppao.couplecanvas.model.isTool
import com.apppao.couplecanvas.service.KeepAliveService
import com.apppao.couplecanvas.sync.MergeEngine
import com.apppao.couplecanvas.sync.PrefsStore
import com.apppao.couplecanvas.sync.StrokeDrawOrder
import com.apppao.couplecanvas.sync.SupabaseApi
import com.apppao.couplecanvas.sync.SyncBookkeeping
import com.apppao.couplecanvas.sync.SyncManager
import com.apppao.couplecanvas.sync.SyncStatus
import com.apppao.couplecanvas.sync.ViewportRect
import com.apppao.couplecanvas.sync.downloadImageBytes
import com.apppao.couplecanvas.widget.PaoWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

enum class WallpaperTarget(val key: String) {
    Home("home"),
    Lock("lock"),
    Both("both");

    companion object {
        fun fromKey(key: String?): WallpaperTarget =
            entries.firstOrNull { it.key == key } ?: Home
    }
}

/** Identidad elegida en este teléfono: separa los mensajes de cada persona. */
enum class AppProfile(val key: String, val label: String) {
    Yo("yo", "Juli"),
    Pao("pao", "Pao");

    companion object {
        /** Autor histórico de las 62 frases y de los mensajes del dueño. */
        const val YO_AUTHOR_ID = "phone-1"

        fun fromKey(key: String?): AppProfile? =
            entries.firstOrNull { it.key == key }
    }
}

/** Estilo del título del inicio: frases que rotan o una cita fija. */
enum class TitleStyle(val key: String) {
    Rotating("rotating"),
    Editorial("editorial");

    companion object {
        fun fromKey(key: String?): TitleStyle? = entries.firstOrNull { it.key == key }
    }
}

/** Las citas se guardan como mensajes cuyo id empieza por este prefijo. */
private const val QUOTE_PREFIX = "quote-"

/** Resultado intermedio de colocar una foto: para enviar y archivar. */
private class PhotoLayerResult(
    val previous: List<Stroke>,
    val layer: Stroke,
    val bytes: ByteArray
)

class PaoViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DrawingRepository(application)
    private val historyRepository = HistoryRepository(application, repository)
    private val preferences = application.getSharedPreferences(
        "pao_preferences",
        android.content.Context.MODE_PRIVATE
    )

    val deviceId: String = preferences.getString("device_id", null)
        ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("device_id", it).apply()
        }

    /**
     * Identidad de sincronización de los trazos: única por instalación física y
     * **nunca** colisiona con el `device_id` histórico `"phone-1"`. Se usa como
     * `sender` de los trazos y como origen/presencia del canal Realtime.
     *
     * Es una preferencia NUEVA (`peer_id`), así que no viaja en respaldos
     * antiguos. Al migrar se reutiliza el `device_id` si ya era un UUID único,
     * para no perder el «deshacer» de trazos previos; si era `"phone-1"` (el
     * valor que colisiona entre dos teléfonos restaurados del mismo respaldo)
     * se genera uno nuevo. Esto corrige el bug B5 (dos teléfonos con el mismo
     * `device_id` se descartaban los trazos entre sí por el filtro de eco).
     */
    private val peerId: String = preferences.getString("peer_id", null)
        ?: run {
            val value = deviceId.takeIf { it != AppProfile.YO_AUTHOR_ID }
                ?: UUID.randomUUID().toString()
            preferences.edit().putString("peer_id", value).apply()
            value
        }

    /**
     * Identidad de los mensajes. En el teléfono del dueño se detecta por el
     * device_id histórico; Pao la elige una vez en la pantalla «Pareja».
     */
    var profile by mutableStateOf<AppProfile?>(
        AppProfile.fromKey(preferences.getString("profile", null))
            ?: if (deviceId == AppProfile.YO_AUTHOR_ID) AppProfile.Yo else AppProfile.Pao
    )
        private set

    val authorId: String
        get() = when (profile) {
            AppProfile.Yo -> AppProfile.YO_AUTHOR_ID
            AppProfile.Pao -> {
                if (deviceId == AppProfile.YO_AUTHOR_ID) {
                    paoAuthorId
                } else {
                    deviceId
                }
            }
            null -> deviceId
        }

    /** Nombre de la otra persona, para etiquetar su vista en el lienzo. */
    val peerLabel: String
        get() = partnerName

    /** Nombres editables de cada identidad. Por defecto: Juli y Pao. */
    var nameYo by mutableStateOf(preferences.getString("name_yo", "Juli") ?: "Juli")
        private set
    var namePao by mutableStateOf(preferences.getString("name_pao", "Pao") ?: "Pao")
        private set

    fun nameFor(profile: AppProfile): String =
        (if (profile == AppProfile.Pao) namePao else nameYo).ifBlank {
            if (profile == AppProfile.Pao) "Pao" else "Juli"
        }

    val myName: String
        get() = nameFor(profile ?: AppProfile.Yo)

    val partnerName: String
        get() = nameFor(if (profile == AppProfile.Pao) AppProfile.Yo else AppProfile.Pao)

    fun updateMyName(value: String) {
        val name = value.take(24)
        if (profile == AppProfile.Pao) {
            namePao = name
            preferences.edit().putString("name_pao", name).apply()
        } else {
            nameYo = name
            preferences.edit().putString("name_yo", name).apply()
        }
        // Comparte el nombre con la pareja (con un pequeño retardo al escribir).
        scheduleProfileSync()
    }

    /** Envía tu perfil (nombre, estilo y subtítulo) a la pareja. */
    fun syncMyName() {
        if (roomCode != null) syncManager.sendProfile(myName, titleStyle.key, mySubtitle)
    }

    private fun scheduleProfileSync() {
        nameSyncJob?.cancel()
        nameSyncJob = viewModelScope.launch {
            delay(500)
            syncMyName()
        }
    }

    /**
     * Identificador de Pao cuando su teléfono trae el mismo device_id que el
     * del dueño (por ejemplo, datos restaurados desde un respaldo).
     */
    private val paoAuthorId: String
        get() {
            preferences.getString("pao_author_id", null)?.let { return it }
            return UUID.randomUUID().toString().also {
                preferences.edit().putString("pao_author_id", it).apply()
            }
        }

    fun selectProfile(selected: AppProfile) {
        profile = selected
        preferences.edit().putString("profile", selected.key).apply()
    }

    private val initialDrawing = repository.load()

    var drawing by mutableStateOf(
        initialDrawing.copy(
            strokes = initialDrawing.strokes.map { stroke ->
                if (stroke.sender.isBlank()) stroke.copy(sender = peerId) else stroke
            }
        )
    )
        private set

    var roomCode by mutableStateOf(preferences.getString("room_code", null))
        private set

    var syncStatus by mutableStateOf(SyncStatus.Disconnected)
        private set

    /** Último encuadre recibido de la otra persona (fracciones del lienzo). */
    var peerViewport by mutableStateOf<ViewportRect?>(null)
        private set

    /** Momento (ms) en que se recibió [peerViewport], para descartarlo si es viejo. */
    var peerViewportAt by mutableStateOf(0L)
        private set

    var persistenceAvailable by mutableStateOf(true)
        private set

    var canRedo by mutableStateOf(false)
        private set

    var recentColors by mutableStateOf(loadRecentColors())
        private set

    /** Último zoom/paneo usado en el lienzo, para restaurarlo al volver a entrar. */
    var canvasViewOffsetX by mutableStateOf(preferences.getFloat("canvas_view_x", 0f))
        private set
    var canvasViewOffsetY by mutableStateOf(preferences.getFloat("canvas_view_y", 0f))
        private set
    var canvasViewScale by mutableStateOf(preferences.getFloat("canvas_view_scale", 1f))
        private set

    var autoWallpaper by mutableStateOf(preferences.getBoolean("auto_wallpaper", false))
        private set

    var wallpaperTarget by mutableStateOf(
        WallpaperTarget.fromKey(preferences.getString("wallpaper_target", null))
    )
        private set

    var wallpaperCrop by mutableStateOf(WallpaperCrop.load(application))
        private set

    var keepAlive by mutableStateOf(preferences.getBoolean("keep_alive", true))
        private set

    var titleMessages by mutableStateOf<List<TitleMessage>>(emptyList())
        private set

    /** Estilo del título del inicio: frases que rotan o cita única (lo que verá la pareja). */
    var titleStyle by mutableStateOf(
        TitleStyle.fromKey(preferences.getString("title_style", null))
            ?: TitleStyle.Editorial
    )
        private set

    /** Estilo que ha elegido la otra persona: determina lo que veo yo en mi inicio. */
    var partnerTitleStyle by mutableStateOf(
        TitleStyle.fromKey(preferences.getString("partner_title_style", null))
            ?: TitleStyle.Editorial
    )
        private set

    fun updateTitleStyle(style: TitleStyle) {
        titleStyle = style
        preferences.edit().putString("title_style", style.key).apply()
        syncMyName()
    }

    /** Subtítulo de la cita que verá la pareja (editable). */
    var mySubtitle by mutableStateOf(
        preferences.getString("editorial_subtitle", "Un lienzo para los dos")
            ?: "Un lienzo para los dos"
    )
        private set

    /** Subtítulo que ha puesto la pareja en su cita. */
    var partnerSubtitle by mutableStateOf(
        preferences.getString("partner_subtitle", "Un lienzo para los dos")
            ?: "Un lienzo para los dos"
    )
        private set

    fun updateMySubtitle(value: String) {
        mySubtitle = value.take(60)
        preferences.edit().putString("editorial_subtitle", mySubtitle).apply()
        scheduleProfileSync()
    }

    /** Mi cita (una por persona), marcada con el prefijo `quote-`. */
    val myQuote: TitleMessage?
        get() = titleMessages.firstOrNull {
            it.id.startsWith(QUOTE_PREFIX) && it.author == authorId
        }

    /** Cita que me ha escrito la otra persona. */
    val partnerQuote: String?
        get() = titleMessages.firstOrNull {
            it.id.startsWith(QUOTE_PREFIX) && it.author != authorId
        }?.text

    fun isQuote(message: TitleMessage): Boolean = message.id.startsWith(QUOTE_PREFIX)

    fun saveMyQuote(text: String, onResult: (Boolean) -> Unit) {
        val trimmed = text.trim().take(120)
        if (trimmed.isEmpty()) return onResult(false)
        val api = ensureMessageApi() ?: return onResult(false)
        val existing = myQuote
        val now = System.currentTimeMillis()
        val newId = if (existing == null) QUOTE_PREFIX + UUID.randomUUID() else null

        viewModelScope.launch {
            val ok = runCatching {
                if (existing != null) {
                    api.updateMessage(existing, trimmed, now, authorId)
                } else {
                    api.addMessage(
                        TitleMessage(
                            id = newId!!,
                            author = authorId,
                            text = trimmed,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
                true
            }.onFailure {
                messagesAvailable = false
                Log.w("PaoMessages", "No se pudo guardar la cita", it)
            }.getOrDefault(false)

            if (ok) {
                val updated = if (existing != null) {
                    titleMessages.map {
                        if (it.id == existing.id) it.copy(text = trimmed, updatedAt = now) else it
                    }
                } else {
                    titleMessages + TitleMessage(
                        id = newId!!,
                        author = authorId,
                        text = trimmed,
                        createdAt = now,
                        updatedAt = now
                    )
                }
                applyMessages(updated)
                messagesAvailable = true
            }
            onResult(ok)
        }
    }

    var messagesAvailable by mutableStateOf(true)
        private set

    private var messageApi: SupabaseApi? = null

    private val redoStack = ArrayDeque<Stroke>()
    private var wallpaperJob: Job? = null
    private var nameSyncJob: Job? = null

    private var persistJob: Job? = null
    private val persistMutex = Mutex()
    private val archiveMutex = Mutex()
    private val dayResetMutex = Mutex()
    private val sync = SyncBookkeeping(object : PrefsStore {
        override fun getStringSet(key: String): Set<String> =
            preferences.getStringSet(key, emptySet()) ?: emptySet()

        override fun putStringSet(key: String, value: Set<String>) {
            preferences.edit().putStringSet(key, value).apply()
        }

        override fun getString(key: String): String? = preferences.getString(key, null)

        override fun putString(key: String, value: String) {
            preferences.edit().putString(key, value).apply()
        }

        override fun remove(key: String) {
            preferences.edit().remove(key).apply()
        }
    })
    private val downloadingImages = mutableSetOf<String>()
    private var historyLoaded = false
    private var seedingDefaults = false

    private lateinit var syncManager: SyncManager

    init {
        sync.load(roomCode)
        syncManager = SyncManager(
            scope = viewModelScope,
            projectUrl = BuildConfig.SUPABASE_URL,
            apiKey = BuildConfig.SUPABASE_KEY,
            peerId = peerId,
            listener = object : SyncManager.Listener {
                override fun onHistory(result: Result<List<Stroke>>) = applyHistory(result)
                override fun onRemoteStroke(stroke: Stroke) = applyRemoteStroke(stroke)
                override fun onRemoteUndo(strokeId: String) = applyRemoteUndo(strokeId)
                override fun onRemoteClear() = applyRemoteClear()

                override fun onRemoteViewport(viewport: ViewportRect) {
                    peerViewport = viewport
                    peerViewportAt = System.currentTimeMillis()
                }

                override fun onRemoteProfile(
                    name: String,
                    titleStyle: String?,
                    subtitle: String?
                ) {
                    val clean = name.take(24)
                    if (clean.isNotBlank()) {
                        // El otro teléfono es la identidad contraria; actualiza su nombre.
                        if (profile == AppProfile.Pao) {
                            nameYo = clean
                            preferences.edit().putString("name_yo", clean).apply()
                        } else {
                            namePao = clean
                            preferences.edit().putString("name_pao", clean).apply()
                        }
                    }
                    // El estilo elegido por la pareja decide lo que veo en mi inicio.
                    TitleStyle.fromKey(titleStyle)?.let { style ->
                        partnerTitleStyle = style
                        preferences.edit()
                            .putString("partner_title_style", style.key)
                            .apply()
                    }
                    if (subtitle != null) {
                        val cleanSubtitle = subtitle.take(60)
                        partnerSubtitle = cleanSubtitle
                        preferences.edit()
                            .putString("partner_subtitle", cleanSubtitle)
                            .apply()
                    }
                }

                override fun onStatus(status: SyncStatus) {
                    syncStatus = status
                    if (status == SyncStatus.Connected) {
                        loadMessages()
                        retryPendingStrokes()
                        syncMyName()
                    }
                }
            }
        )

        if (drawing != initialDrawing) {
            persist()
        }

        val currentRoom = roomCode?.takeIf { it.isNotBlank() }
        if (currentRoom != null) {
            syncManager.connect(currentRoom)
        } else {
            historyLoaded = true
            ensureToday()
        }
        updateKeepAliveService()
        configureMessages()
        ensureImagesDownloaded()
    }

    fun commitStroke(stroke: Stroke, canvasWidth: Int, canvasHeight: Int) {
        val identified = stroke.copy(
            id = UUID.randomUUID().toString(),
            sender = peerId,
            createdAt = System.currentTimeMillis()
        )
        val today = LocalDate.now().toString()
        val markerDay = drawing.strokes.lastOrNull { it.isDayMarker }?.dayKey
        if (historyLoaded && markerDay != null && markerDay != today) {
            // Cambio de día: reinicia y después añade el trazo; antes se perdía.
            viewModelScope.launch {
                dayResetMutex.withLock {
                    resetDayIfNeeded()
                    addStroke(identified, canvasWidth, canvasHeight)
                }
            }
            return
        }
        addStroke(identified, canvasWidth, canvasHeight)
    }

    private fun addStroke(
        stroke: Stroke,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        clearRedo()
        val hasSource = drawing.canvasWidth > 0 &&
            drawing.canvasHeight > 0 &&
            drawing.strokes.any { !it.isDayMarker }

        drawing = drawing.copy(
            strokes = drawing.strokes + stroke,
            canvasWidth = if (hasSource) drawing.canvasWidth else canvasWidth,
            canvasHeight = if (hasSource) drawing.canvasHeight else canvasHeight
        )
        persist()
        sendLocalStroke(stroke)
    }

    fun undo() {
        val target = drawing.strokes.lastOrNull {
            it.sender == peerId && !it.isDayMarker
        } ?: return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.id == target.id })
        sync.markDeleted(listOf(target.id))
        redoStack.addLast(target)
        canRedo = true
        persist()
        sync.clearPending(target.id)
        syncManager.sendUndo(target.id)
    }

    fun redo() {
        val stroke = redoStack.removeLastOrNull() ?: return
        sync.unmarkDeleted(stroke.id)
        drawing = drawing.copy(
            strokes = (drawing.strokes + stroke).sortedWith(StrokeDrawOrder)
        )
        canRedo = redoStack.isNotEmpty()
        persist()
        sendLocalStroke(stroke)
    }

    fun clear() {
        clearRedo()
        val content = drawing.strokes.filter { !it.isDayMarker }
        if (content.isEmpty()) return

        sync.markDeleted(content.map { it.id })
        val marker = drawing.strokes.lastOrNull { it.isDayMarker }
        drawing = Drawing(
            canvasWidth = drawing.canvasWidth,
            canvasHeight = drawing.canvasHeight,
            strokes = listOfNotNull(marker)
        )
        persist()
        sync.clearAllPending()
        syncManager.sendClear()
        marker?.let { sendLocalStroke(it) }
    }

    fun connectRoom(code: String) {
        val normalized = code.trim().uppercase().take(8)
        roomCode = normalized.ifBlank { null }
        preferences.edit().putString("room_code", roomCode).apply()
        sync.load(roomCode)
        // Al cambiar de sala, descarta el encuadre de la anterior.
        peerViewport = null
        peerViewportAt = 0L

        val current = roomCode
        if (current != null) {
            syncStatus = SyncStatus.Connecting
            syncManager.connect(current)
        } else {
            syncManager.disconnect()
        }
        updateKeepAliveService()
        configureMessages()
    }

    fun newRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = (1..8).map { alphabet.random() }.joinToString("")
        connectRoom(code)
        return code
    }

    /** Comparte el encuadre visible con la otra persona (efímero, sin persistir). */
    fun sendViewport(viewport: ViewportRect) {
        syncManager.sendViewport(viewport)
    }

    /** Actualiza en memoria el último zoom/paneo del lienzo. */
    fun updateCanvasView(offsetX: Float, offsetY: Float, scale: Float) {
        canvasViewOffsetX = offsetX
        canvasViewOffsetY = offsetY
        canvasViewScale = scale
    }

    /** Guarda el último zoom/paneo del lienzo para la próxima entrada. */
    fun saveCanvasView() {
        preferences.edit()
            .putFloat("canvas_view_x", canvasViewOffsetX)
            .putFloat("canvas_view_y", canvasViewOffsetY)
            .putFloat("canvas_view_scale", canvasViewScale)
            .apply()
    }

    fun render(drawing: Drawing, width: Int, height: Int) =
        repository.renderToBitmap(drawing, width, height)

    fun renderContent(drawing: Drawing, maxDimension: Int = 4096) =
        repository.renderContent(drawing, maxDimension)

    fun renderForeground(drawing: Drawing, width: Int, height: Int) =
        repository.renderForegroundToBitmap(drawing, width, height)

    fun saveNow() {
        persist()
    }

    fun refreshSync() {
        updateKeepAliveService()
        if (roomCode == null) {
            historyLoaded = true
            ensureToday()
            return
        }
        // Solo reconectar si el canal no está vivo. Si sigue conectado, ya está
        // al día (el WebSocket no perdió mensajes) y reconectar forzaría una
        // descarga completa innecesaria (egress). Esto evita bajar todo el
        // dibujo en cada reanudación de la app.
        if (syncStatus != SyncStatus.Connected) {
            syncManager.reconnectNow()
        }
        loadMessages()
    }

    fun setKeepAliveEnabled(enabled: Boolean) {
        keepAlive = enabled
        preferences.edit().putBoolean("keep_alive", enabled).apply()
        updateKeepAliveService()
    }

    private fun updateKeepAliveService() {
        val app = getApplication<Application>()
        val intent = Intent(app, KeepAliveService::class.java)
        if (keepAlive && !roomCode.isNullOrBlank()) {
            runCatching { ContextCompat.startForegroundService(app, intent) }
        } else {
            runCatching { app.stopService(intent) }
        }
    }

    /**
     * Envía un trazo propio y lo mantiene marcado hasta que Supabase confirma
     * que lo guardó. Si la red falla, no se descarta al reconectar.
     */
    private fun sendLocalStroke(stroke: Stroke) {
        sync.markPending(stroke.id)
        syncManager.sendStroke(stroke) { ok ->
            if (ok) {
                sync.clearPending(stroke.id)
            } else {
                retryPending(stroke, 5_000)
            }
        }
    }

    private fun sendStartDay(marker: Stroke) {
        sync.markPending(marker.id)
        syncManager.startDay(marker) { ok ->
            if (ok) {
                sync.clearPending(marker.id)
                sync.clearPendingDayResetMarker()
                val today = LocalDate.now().toString()
                if (drawing.strokes.lastOrNull { it.isDayMarker }?.dayKey == today) {
                    drawing.strokes
                        .filter { !it.isDayMarker }
                        .forEach { sendLocalStroke(it) }
                }
            } else {
                retryStartDay(marker)
            }
        }
    }

    private fun retryStartDay(marker: Stroke) {
        viewModelScope.launch {
            delay(5_000)
            if (sync.pendingDayResetMarkerId() != marker.id) return@launch
            val current = drawing.strokes.lastOrNull { it.isDayMarker }
            if (current?.id != marker.id) return@launch
            sendStartDay(current)
        }
    }

    private fun resumePendingDayReset() {
        if (roomCode == null) return
        val markerId = sync.pendingDayResetMarkerId() ?: return
        val today = LocalDate.now().toString()
        val marker = drawing.strokes.lastOrNull {
            it.isDayMarker && it.dayKey == today
        }
        if (marker == null || marker.id != markerId) {
            sync.clearPendingDayResetMarker()
            return
        }
        sendStartDay(marker)
    }

    private fun retryPending(stroke: Stroke, delayMs: Long) {
        viewModelScope.launch {
            delay(delayMs)
            if (!sync.isPending(stroke.id)) return@launch
            syncManager.persistStroke(stroke) { ok ->
                if (ok) {
                    sync.clearPending(stroke.id)
                } else {
                    retryPending(stroke, (delayMs * 2).coerceAtMost(60_000))
                }
            }
        }
    }

    private fun retryPendingStrokes() {
        if (roomCode == null) return
        if (sync.pendingDayResetMarkerId() != null) {
            resumePendingDayReset()
            return
        }
        val localIds = drawing.strokes.map { it.id }.toSet()
        sync.retainPending(localIds)
        drawing.strokes
            .filter { sync.isPending(it.id) }
            .forEach { stroke ->
                syncManager.persistStroke(stroke) { ok ->
                    if (ok) {
                        sync.clearPending(stroke.id)
                    } else {
                        retryPending(stroke, 5_000)
                    }
                }
            }
    }

    private fun configureMessages() {
        val room = roomCode
        messageApi = room?.takeIf { it.isNotBlank() }?.let {
            SupabaseApi(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, it)
        }
        if (messageApi == null) {
            titleMessages = emptyList()
        } else {
            loadMessages()
        }
    }

    private fun ensureMessageApi(): SupabaseApi? {
        val code = roomCode?.takeIf { it.isNotBlank() } ?: return null
        return messageApi ?: SupabaseApi(
            BuildConfig.SUPABASE_URL,
            BuildConfig.SUPABASE_KEY,
            code
        ).also { messageApi = it }
    }

    fun loadMessages() {
        val api = ensureMessageApi() ?: return
        viewModelScope.launch {
            runCatching { api.fetchMessages() }
                .onSuccess { messages ->
                    applyMessages(messages)
                    inferProfileFromMessages(messages)
                    messagesAvailable = true
                    maybeSeedDefaultMessages()
                }
                .onFailure {
                    messagesAvailable = false
                    Log.w("PaoMessages", "No se pudieron cargar los mensajes", it)
                }
        }
    }

    /**
     * Si este teléfono ya firmó mensajes en la sala, es el de Pao aunque se
     * hubiera elegido «Julio» por error. Los mensajes del dueño usan phone-1.
     */
    private fun inferProfileFromMessages(messages: List<TitleMessage>) {
        if (deviceId == AppProfile.YO_AUTHOR_ID) return
        if (!messages.any { it.author == deviceId }) return
        if (profile == AppProfile.Pao) return

        profile = AppProfile.Pao
        preferences.edit().putString("profile", AppProfile.Pao.key).apply()
    }

    private fun applyMessages(messages: List<TitleMessage>) {
        titleMessages = messages
    }

    private fun maybeSeedDefaultMessages() {
        val room = roomCode?.takeIf { it.isNotBlank() } ?: return
        if (authorId != AppProfile.YO_AUTHOR_ID) return
        val prefKey = "defaults_migrated_$room"
        if (preferences.getBoolean(prefKey, false)) return

        if (titleMessages.any { it.id.startsWith("default-$room-") }) {
            preferences.edit().putBoolean(prefKey, true).apply()
            return
        }

        val api = ensureMessageApi() ?: return
        if (seedingDefaults) return
        seedingDefaults = true

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val messages = DefaultTitleMessages.mapIndexed { index, text ->
                TitleMessage(
                    id = "default-$room-${index.toString().padStart(2, '0')}",
                    author = authorId,
                    text = text,
                    createdAt = now + index,
                    updatedAt = now + index
                )
            }

            val ok = runCatching {
                messages.forEach { api.addMessage(it) }
                true
            }.getOrDefault(false)

            if (ok) {
                preferences.edit().putBoolean(prefKey, true).apply()
                loadMessages()
            }
            seedingDefaults = false
        }
    }

    fun addTitleMessage(text: String, onResult: (Boolean) -> Unit) {
        if (profile == null) return onResult(false)
        val api = ensureMessageApi() ?: return onResult(false)
        val trimmed = text.trim().take(80)
        if (trimmed.isEmpty()) return onResult(false)

        val now = System.currentTimeMillis()
        val message = TitleMessage(
            id = UUID.randomUUID().toString(),
            author = authorId,
            text = trimmed,
            createdAt = now,
            updatedAt = now
        )

        viewModelScope.launch {
            val ok = runCatching {
                api.addMessage(message)
                true
            }.onFailure {
                Log.w("PaoMessages", "No se pudo añadir el mensaje", it)
            }.getOrDefault(false)

            if (ok) {
                applyMessages(titleMessages + message)
                messagesAvailable = true
            }
            onResult(ok)
        }
    }

    fun updateTitleMessage(
        message: TitleMessage,
        text: String,
        onResult: (Boolean) -> Unit
    ) {
        if (message.author != authorId) return onResult(false)
        val api = ensureMessageApi() ?: return onResult(false)
        val trimmed = text.trim().take(80)
        if (trimmed.isEmpty()) return onResult(false)

        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val ok = runCatching {
                api.updateMessage(message, trimmed, now, authorId)
                true
            }.onFailure {
                messagesAvailable = false
                Log.w("PaoMessages", "No se pudo actualizar el mensaje", it)
            }.getOrDefault(false)

            if (ok) {
                applyMessages(
                    titleMessages.map {
                        if (it.id == message.id) {
                            it.copy(text = trimmed, updatedAt = now)
                        } else {
                            it
                        }
                    }
                )
            }
            onResult(ok)
        }
    }

    fun deleteTitleMessage(message: TitleMessage, onResult: (Boolean) -> Unit) {
        if (message.author != authorId) return onResult(false)
        val api = ensureMessageApi() ?: return onResult(false)

        viewModelScope.launch {
            val ok = runCatching {
                api.deleteMessage(message, authorId)
                true
            }.onFailure {
                messagesAvailable = false
                Log.w("PaoMessages", "No se pudo eliminar el mensaje", it)
            }.getOrDefault(false)

            if (ok) {
                applyMessages(titleMessages.filterNot { it.id == message.id })
            }
            onResult(ok)
        }
    }

    fun setAsWallpaper(target: WallpaperTarget, onDone: (Boolean) -> Unit) {
        wallpaperTarget = target
        preferences.edit().putString("wallpaper_target", target.key).apply()
        applyWallpaper(target, onDone)
    }

    /** Guarda el recorte elegido para cualquier fondo, sin aplicar uno estático. */
    fun saveWallpaperCrop(crop: WallpaperCrop) {
        val safe = crop.safe()
        val app = getApplication<Application>()
        wallpaperCrop = safe
        WallpaperCrop.save(app, safe)
        notifyDrawingUpdated(app)
    }

    /** Guarda el recorte elegido y lo aplica como fondo. */
    fun setAsWallpaper(
        target: WallpaperTarget,
        crop: WallpaperCrop,
        onDone: (Boolean) -> Unit
    ) {
        saveWallpaperCrop(crop)
        setAsWallpaper(target, onDone)
    }

    fun clearWallpaperCrop() {
        val app = getApplication<Application>()
        wallpaperCrop = null
        WallpaperCrop.clear(app)
        notifyDrawingUpdated(app)
    }

    fun setAutoWallpaperEnabled(enabled: Boolean) {
        autoWallpaper = enabled
        preferences.edit().putBoolean("auto_wallpaper", enabled).apply()

        if (enabled) {
            if (drawing.strokes.isNotEmpty()) {
                applyWallpaper(wallpaperTarget) { }
            }
        } else {
            wallpaperJob?.cancel()
        }
    }

    private fun applyWallpaper(target: WallpaperTarget, onDone: (Boolean) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val metrics = app.resources.displayMetrics
                    val bitmap = renderWallpaperBitmap(
                        metrics.widthPixels,
                        metrics.heightPixels
                    )
                    WallpaperManager.getInstance(app).setBitmap(
                        bitmap,
                        null,
                        true,
                        flagsFor(target)
                    )
                    bitmap.recycle()
                    true
                }.getOrDefault(false)
            }
            onDone(ok)
        }
    }

    private fun renderWallpaperBitmap(
        width: Int,
        height: Int
    ): Bitmap {
        val crop = wallpaperCrop ?: WallpaperCrop()
        return repository.renderCroppedToBitmap(drawing, width, height, crop)
    }

    /** Vista previa exacta del fondo (misma composición que se aplicará). */
    fun renderCropPreview(width: Int, height: Int, crop: WallpaperCrop): Bitmap =
        repository.renderCroppedToBitmap(drawing, width, height, crop)

    private fun flagsFor(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.Home -> WallpaperManager.FLAG_SYSTEM
        WallpaperTarget.Lock -> WallpaperManager.FLAG_LOCK
        WallpaperTarget.Both -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    private fun scheduleAutoWallpaper() {
        if (!autoWallpaper) return

        val app = getApplication<Application>()
        wallpaperJob?.cancel()
        wallpaperJob = viewModelScope.launch(Dispatchers.IO) {
            // Espera a que el dibujo se quede quieto para no cambiar el fondo en cada trazo.
            delay(1_200)
            runCatching {
                val metrics = app.resources.displayMetrics
                val bitmap = renderWallpaperBitmap(
                    metrics.widthPixels,
                    metrics.heightPixels
                )
                WallpaperManager.getInstance(app).setBitmap(
                    bitmap,
                    null,
                    true,
                    flagsFor(wallpaperTarget)
                )
                bitmap.recycle()
            }.onFailure {
                Log.w("PaoWallpaper", "No se pudo actualizar el fondo automáticamente", it)
            }
        }
    }

    fun saveToGallery(onResult: (Boolean) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val metrics = app.resources.displayMetrics
                    val width =
                        if (drawing.canvasWidth > 0) drawing.canvasWidth else metrics.widthPixels
                    val height =
                        if (drawing.canvasHeight > 0) drawing.canvasHeight else metrics.heightPixels
                    val bitmap = repository.renderToBitmap(drawing, width, height)
                    GallerySaver.save(app, bitmap)
                    bitmap.recycle()
                    true
                }.getOrDefault(false)
            }
            onResult(ok)
        }
    }

    fun setBackgroundPhoto(
        bitmap: Bitmap,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        onResult: (Boolean) -> Unit
    ) = savePhotoLayer(
        bitmap, offsetX, offsetY, scale, canvasWidth, canvasHeight,
        asBackground = true, onResult = onResult
    )

    /** Añade una imagen por encima de los trazos actuales. */
    fun addOverlayImage(
        bitmap: Bitmap,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        onResult: (Boolean) -> Unit
    ) = savePhotoLayer(
        bitmap, offsetX, offsetY, scale, canvasWidth, canvasHeight,
        asBackground = false, onResult = onResult
    )

    private fun savePhotoLayer(
        bitmap: Bitmap,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        asBackground: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val output = ByteArrayOutputStream()
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 75, output)) {
                        error("No se pudo comprimir la foto")
                    }
                    val bytes = output.toByteArray()
                    val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

                    val sourceWidth = if (drawing.canvasWidth > 0) {
                        drawing.canvasWidth
                    } else {
                        canvasWidth
                    }
                    val sourceHeight = if (drawing.canvasHeight > 0) {
                        drawing.canvasHeight
                    } else {
                        canvasHeight
                    }
                    val boardWidth = canvasWidth.toFloat().coerceAtLeast(1f)
                    val boardHeight = canvasHeight.toFloat().coerceAtLeast(1f)
                    val safeSourceWidth = sourceWidth.coerceAtLeast(1).toFloat()
                    val safeSourceHeight = sourceHeight.coerceAtLeast(1).toFloat()
                    val imageWidth = bitmap.width.toFloat().coerceAtLeast(1f)
                    val imageHeight = bitmap.height.toFloat().coerceAtLeast(1f)

                    val boardFit = minOf(boardWidth / imageWidth, boardHeight / imageHeight)
                    val sourceFit = minOf(
                        safeSourceWidth / imageWidth,
                        safeSourceHeight / imageHeight
                    )

                    val boardDrawWidth = imageWidth * boardFit * scale
                    val boardDrawHeight = imageHeight * boardFit * scale
                    val boardLeft = (boardWidth - boardDrawWidth) / 2f + offsetX
                    val boardTop = (boardHeight - boardDrawHeight) / 2f + offsetY

                    val renderFit = minOf(
                        boardWidth / safeSourceWidth,
                        boardHeight / safeSourceHeight
                    )
                    val renderOffsetX = (boardWidth - safeSourceWidth * renderFit) / 2f
                    val renderOffsetY = (boardHeight - safeSourceHeight * renderFit) / 2f
                    val sourceLeft = (boardLeft - renderOffsetX) / renderFit
                    val sourceTop = (boardTop - renderOffsetY) / renderFit
                    val sourceDrawWidth = imageWidth * sourceFit * scale
                    val sourceDrawHeight = imageHeight * sourceFit * scale
                    val storedOffsetX =
                        sourceLeft - (safeSourceWidth - sourceDrawWidth) / 2f
                    val storedOffsetY =
                        sourceTop - (safeSourceHeight - sourceDrawHeight) / 2f

                    val layer = Stroke(
                        id = UUID.randomUUID().toString(),
                        sender = peerId,
                        createdAt = System.currentTimeMillis(),
                        tool = if (asBackground) StrokeTool.Background.key else StrokeTool.Image.key,
                        imageBase64 = base64,
                        imageScale = scale,
                        imageOffsetX = storedOffsetX,
                        imageOffsetY = storedOffsetY
                    )
                    val previous = if (asBackground) {
                        drawing.strokes.filter { it.isTool(StrokeTool.Background) }
                    } else {
                        emptyList()
                    }
                    val baseStrokes = if (asBackground) {
                        drawing.strokes.filterNot { it.isTool(StrokeTool.Background) }
                    } else {
                        drawing.strokes
                    }

                    drawing = drawing.copy(
                        strokes = baseStrokes + layer,
                        canvasWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else canvasWidth,
                        canvasHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else canvasHeight
                    )
                    persist()
                    PhotoLayerResult(previous, layer, bytes)
                }.getOrNull()
            }
            if (result == null) {
                onResult(false)
                return@launch
            }

            result.previous.forEach {
                sync.clearPending(it.id)
                syncManager.sendUndo(it.id)
            }
            // La foto ya está guardada en local: desbloquea la UI y sube la
            // imagen a Storage en segundo plano para no enviar base64 por el
            // canal (ni por Realtime ni por las RPC).
            onResult(true)

            val uploaded = withContext(Dispatchers.IO) {
                val api = ensureMessageApi() ?: return@withContext null
                val path = "${roomCode ?: "local"}/${result.layer.id}.jpg"
                api.uploadImage(path, result.bytes)
            }
            val finalLayer = if (uploaded != null) {
                result.layer.copy(imageUrl = uploaded)
            } else {
                // Sin URL (bucket no listo / sin red): se sincroniza con base64.
                result.layer
            }
            if (uploaded != null) {
                drawing = drawing.copy(
                    strokes = drawing.strokes.map {
                        if (it.id == finalLayer.id) finalLayer else it
                    }
                )
                persist()
            }
            sendLocalStroke(finalLayer)
        }
    }

    fun removeBackgroundPhoto() {
        val backgrounds = drawing.strokes.filter { it.isTool(StrokeTool.Background) }
        if (backgrounds.isEmpty()) return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.isTool(StrokeTool.Background) })
        persist()
        backgrounds.forEach {
            sync.clearPending(it.id)
            syncManager.sendUndo(it.id)
        }
    }

    fun rememberColor(argb: Long) {
        val normalized = argb and 0xFFFFFFFFL
        val updated = (listOf(normalized) + recentColors.filter { it != normalized }).take(5)
        recentColors = updated
        preferences.edit().putString("recent_colors", updated.joinToString(",")).apply()
    }

    private fun loadRecentColors(): List<Long> =
        preferences.getString("recent_colors", null)
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?: emptyList()

    fun setBackgroundColor(argb: Long) {
        val normalized = argb and 0xFFFFFFFFL
        val stroke = Stroke(
            id = UUID.randomUUID().toString(),
            sender = peerId,
            createdAt = System.currentTimeMillis(),
            tool = StrokeTool.BackgroundColor.key,
            colorArgb = normalized
        )
        val previous = drawing.strokes.filter { it.isTool(StrokeTool.BackgroundColor) }
        drawing = drawing.copy(
            strokes = drawing.strokes.filterNot { it.isTool(StrokeTool.BackgroundColor) } + stroke
        )
        previous.forEach {
            sync.clearPending(it.id)
            syncManager.sendUndo(it.id)
        }
        persist()
        sendLocalStroke(stroke)
    }

    fun ensureToday() {
        viewModelScope.launch {
            dayResetMutex.withLock {
                resetDayIfNeeded()
            }
        }
    }

    private suspend fun resetDayIfNeeded() {
        val today = LocalDate.now().toString()
        val marker = drawing.strokes.lastOrNull { it.isDayMarker }
        val markerDay = marker?.dayKey

        if (markerDay == today) return

        if (markerDay == null) {
            appendDayMarker(today)
            return
        }

        val snapshot = drawing
        val startOfToday = runCatching {
            LocalDate.now()
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())

        val oldStrokes = snapshot.strokes.filter {
            it.isDayMarker || it.createdAt < startOfToday
        }
        val newStrokes = snapshot.strokes.filter {
            !it.isDayMarker && it.createdAt >= startOfToday
        }
        val oldSnapshot = snapshot.copy(strokes = oldStrokes)
        archiveSnapshot(markerDay, oldSnapshot)

        val newMarker = dayMarker(today)
        drawing = drawing.copy(strokes = listOf(newMarker) + newStrokes)
        // Nuevo día: las lápidas de ayer ya no aplican.
        sync.clearDeleted()
        val keepPending = (newStrokes.map { it.id } + newMarker.id).toSet()
        sync.retainPending(keepPending)
        sync.setPendingDayResetMarker(newMarker.id)
        newStrokes.forEach { sync.markPending(it.id) }
        persist()
        sendStartDay(newMarker)
    }

    /** Archiva un dibujo de un día anterior si este teléfono aún conserva la copia. */
    private fun archivePastDay(snapshot: Drawing) {
        val markerDay = snapshot.strokes
            .lastOrNull { it.isDayMarker }
            ?.dayKey
            ?: return
        if (markerDay == LocalDate.now().toString()) return
        viewModelScope.launch { archiveSnapshot(markerDay, snapshot) }
    }

    private suspend fun archiveSnapshot(day: String, snapshot: Drawing) {
        val hasContent = snapshot.strokes.any { it.isContent }
        if (!hasContent) return

        archiveMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching { historyRepository.archive(day, snapshot) }
                    .onFailure {
                        Log.w("PaoHistory", "No se pudo archivar el dibujo de $day", it)
                    }
            }
        }
        uploadHistory(day, snapshot)
    }

    private fun uploadHistory(day: String, drawing: Drawing) {
        val api = ensureMessageApi() ?: return
        val author = authorId
        val createdAt = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                api.saveHistory(HistoryRecord(day, author, drawing, createdAt))
            }.onFailure {
                Log.w("PaoHistory", "No se pudo subir el historial de $day", it)
            }
        }
    }

    /** Trae el historial de la nube y sube el que solo esté en este teléfono. */
    suspend fun refreshHistory() {
        val api = ensureMessageApi() ?: return

        // 1) Lista ligera de días en la nube; evita descargar payloads completos
        //    (con las fotos en base64) cada vez que se abre el historial.
        val remoteDays = runCatching { api.fetchHistoryDays() }
            .onFailure { Log.w("PaoHistory", "No se pudo listar el historial remoto", it) }
            .getOrNull()
            ?: return
        val remoteDaySet = remoteDays.toSet()

        val local = withContext(Dispatchers.IO) { historyRepository.localDrawings() }
        val localDaySet = local.mapTo(HashSet()) { it.first }

        // 2) Solo descargar si la nube tiene días que este teléfono no tiene.
        if (remoteDaySet.any { it !in localDaySet }) {
            val remote = runCatching { api.fetchHistory() }
                .onFailure { Log.w("PaoHistory", "No se pudo cargar el historial remoto", it) }
                .getOrNull()
            if (remote != null) {
                withContext(Dispatchers.IO) {
                    remote.forEach { record ->
                        runCatching {
                            val resolved = record.payload.copy(
                                strokes = record.payload.strokes.map { resolveSyncImage(it) }
                            )
                            historyRepository.import(record.day, resolved)
                        }.onFailure {
                            Log.w("PaoHistory", "No se pudo importar el historial de ${record.day}", it)
                        }
                    }
                }
            }
        }

        // 3) Subir los días que solo este teléfono tiene.
        val author = authorId
        local.filter { (day, _) -> day !in remoteDaySet }
            .forEach { (day, drawing) ->
                runCatching {
                    api.saveHistory(HistoryRecord(day, author, drawing, System.currentTimeMillis()))
                }.onFailure {
                    Log.w("PaoHistory", "No se pudo subir el historial de $day", it)
                }
            }
    }

    private fun appendDayMarker(day: String) {
        val marker = dayMarker(day)
        drawing = drawing.copy(strokes = drawing.strokes + marker)
        persist()
        sendLocalStroke(marker)
    }

    private fun dayMarker(day: String): Stroke {
        val createdAt = runCatching {
            LocalDate.parse(day)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())

        return Stroke(
            id = "day-${roomCode ?: "local"}-$day",
            sender = peerId,
            createdAt = createdAt,
            tool = StrokeTool.DayMarker.key,
            dayKey = day
        )
    }



    override fun onCleared() {
        syncManager.disconnect()
        super.onCleared()
    }

    private fun clearRedo() {
        redoStack.clear()
        canRedo = false
    }

    private fun applyHistory(result: Result<List<Stroke>>) {
        historyLoaded = true
        result.onSuccess { remote ->
            // Antes de aceptar el estado remoto, guarda el dibujo de ayer si
            // este teléfono todavía lo tiene (el otro pudo reiniciar la sala).
            archivePastDay(drawing)
            clearRedo()
            persistenceAvailable = true
            val code = roomCode ?: return@onSuccess
            val initialized = preferences.getBoolean("room_initialized_$code", false)

            val remoteIds = remote.mapTo(HashSet()) { it.id }
            if (remoteIds.isNotEmpty()) sync.removePending(remoteIds)

            val merge = MergeEngine.mergeHistory(
                local = drawing.strokes,
                remote = remote,
                pendingIds = sync.pendingIds,
                pendingDayResetMarkerId = sync.pendingDayResetMarkerId(),
                initialized = initialized,
                now = System.currentTimeMillis(),
                deletedIds = sync.deletedIds
            )

            sync.replacePending(merge.pendingIds)
            if (merge.initialized == true) {
                preferences.edit().putBoolean("room_initialized_$code", true).apply()
            }

            if (merge.strokes != drawing.strokes) {
                drawing = drawing.copy(strokes = merge.strokes)
                persist()
            }
            merge.toSend.forEach { sendLocalStroke(it) }
            ensureImagesDownloaded()
        }.onFailure {
            persistenceAvailable = false
            Log.w("PaoSync", "No se pudo cargar el historial de la sala", it)
        }
        ensureToday()
    }

    private fun applyRemoteStroke(stroke: Stroke) {
        val startOfToday = MergeEngine.startOfTodayMs(System.currentTimeMillis())
        val merge = MergeEngine.mergeRemoteStroke(drawing.strokes, stroke, startOfToday, sync.deletedIds)
        if (merge.strokes == drawing.strokes) return

        merge.archiveStrokes?.let { old ->
            archivePastDay(drawing.copy(strokes = old))
        }
        merge.toUndo.forEach { id ->
            sync.clearPending(id)
            syncManager.sendUndo(id)
        }
        sync.replacePending(merge.pendingIds)
        // El original solo limpiaba el redo en el trazo normal; se mantiene ese
        // comportamiento, y en el reinicio de día se descartan las lápidas de ayer.
        if (merge.archiveStrokes == null) {
            clearRedo()
        } else {
            sync.clearDeleted()
        }

        drawing = drawing.copy(strokes = merge.strokes)
        persist()
        merge.toSend.forEach { sendLocalStroke(it) }
        ensureImagesDownloaded()
    }

    /**
     * Descarga las imágenes que llegaron como URL (sin base64) y las incrusta
     * en el trazo local para renderizarlas sin volver a bajarlas. Complementa a
     * `Stroke.forSync()`: el canal solo lleva la URL; el base64 se recupera aquí
     * una vez y se guarda en local.
     */
    private fun ensureImagesDownloaded() {
        val targets = drawing.strokes.filter {
            it.imageUrl != null && it.imageBase64 == null && it.id !in downloadingImages
        }
        if (targets.isEmpty()) return
        targets.forEach { stroke ->
            val url = stroke.imageUrl ?: return@forEach
            val id = stroke.id
            downloadingImages += id
            viewModelScope.launch {
                val bytes = withContext(Dispatchers.IO) { downloadImageBytes(url) }
                downloadingImages -= id
                if (bytes == null) return@launch
                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val current = drawing.strokes.firstOrNull { it.id == id }
                if (current == null || current.imageBase64 != null) return@launch
                drawing = drawing.copy(
                    strokes = drawing.strokes.map {
                        if (it.id == id) it.copy(imageBase64 = base64) else it
                    }
                )
                persist()
            }
        }
    }

    /**
     * Completa el base64 de una imagen que vino como URL. Se usa al importar el
     * historial para que la miniatura se renderice con la foto. Bloqueante:
     * debe llamarse desde IO.
     */
    private fun resolveSyncImage(stroke: Stroke): Stroke {
        val url = stroke.imageUrl ?: return stroke
        if (stroke.imageBase64 != null) return stroke
        val bytes = downloadImageBytes(url) ?: return stroke
        return stroke.copy(imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP))
    }

    private fun applyRemoteUndo(strokeId: String) {
        sync.clearPending(strokeId)
        sync.markDeleted(listOf(strokeId))
        val merge = MergeEngine.mergeRemoteUndo(drawing.strokes, strokeId)
        if (merge.strokes == drawing.strokes) return
        clearRedo()
        drawing = drawing.copy(strokes = merge.strokes)
        persist()
    }

    private fun applyRemoteClear() {
        archivePastDay(drawing)
        clearRedo()
        val before = drawing.strokes.mapTo(HashSet()) { it.id }
        val merge = MergeEngine.mergeRemoteClear(
            local = drawing.strokes,
            pendingIds = sync.pendingIds,
            pendingDayResetMarkerId = sync.pendingDayResetMarkerId()
        )
        sync.replacePending(merge.pendingIds)
        if (merge.strokes == drawing.strokes) return
        // Los que desaparecen por la limpieza remota no deben resucitar.
        val kept = merge.strokes.mapTo(HashSet()) { it.id }
        sync.markDeleted(before - kept)
        drawing = drawing.copy(strokes = merge.strokes)
        persist()
        merge.toSend.forEach { sendLocalStroke(it) }
    }

    private fun persist() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                repository.save(drawing)

                // Pequeño debounce para no regenerar el PNG en cada trazo.
                delay(400)

                // Se lee el estado más reciente para que el PNG final coincida
                // siempre con el último trazo, aunque haya renders en cola.
                val snapshot = drawing
                repository.save(snapshot)

                val app = getApplication<Application>()
                val metrics = app.resources.displayMetrics
                val bitmapWidth =
                    if (snapshot.canvasWidth > 0) snapshot.canvasWidth else metrics.widthPixels
                val bitmapHeight =
                    if (snapshot.canvasHeight > 0) snapshot.canvasHeight else metrics.heightPixels
                val bitmap = repository.renderToBitmap(snapshot, bitmapWidth, bitmapHeight)
                repository.savePng(bitmap)
                bitmap.recycle()

                PaoWidgetProvider.updateAll(app)
                notifyDrawingUpdated(app)
            }
            scheduleAutoWallpaper()
        }
    }
}
