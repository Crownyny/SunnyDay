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
import com.apppao.couplecanvas.model.TitleMessage
import com.apppao.couplecanvas.service.KeepAliveService
import com.apppao.couplecanvas.sync.SupabaseApi
import com.apppao.couplecanvas.sync.SyncManager
import com.apppao.couplecanvas.sync.SyncStatus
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
    Yo("yo", "Julio"),
    Pao("pao", "Pao");

    companion object {
        /** Autor histórico de las 62 frases y de los mensajes del dueño. */
        const val YO_AUTHOR_ID = "phone-1"

        fun fromKey(key: String?): AppProfile? =
            entries.firstOrNull { it.key == key }
    }
}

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
     * Identidad de los mensajes. En el teléfono del dueño se detecta por el
     * device_id histórico; Pao la elige una vez en la pantalla «Pareja».
     */
    var profile by mutableStateOf(
        AppProfile.fromKey(preferences.getString("profile", null))
            ?: if (deviceId == AppProfile.YO_AUTHOR_ID) AppProfile.Yo else null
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
                if (stroke.sender.isBlank()) stroke.copy(sender = deviceId) else stroke
            }
        )
    )
        private set

    var roomCode by mutableStateOf(preferences.getString("room_code", null))
        private set

    var syncStatus by mutableStateOf(SyncStatus.Disconnected)
        private set

    var persistenceAvailable by mutableStateOf(true)
        private set

    var canRedo by mutableStateOf(false)
        private set

    var recentColors by mutableStateOf(loadRecentColors())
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

    var messagesAvailable by mutableStateOf(true)
        private set

    private var messageApi: SupabaseApi? = null

    private val redoStack = ArrayDeque<Stroke>()
    private var wallpaperJob: Job? = null

    private var persistJob: Job? = null
    private val persistMutex = Mutex()
    private val archiveMutex = Mutex()
    private val dayResetMutex = Mutex()
    private val pendingUploads = mutableSetOf<String>()
    private var historyLoaded = false
    private var seedingDefaults = false

    private lateinit var syncManager: SyncManager

    init {
        loadPending(roomCode)
        syncManager = SyncManager(
            scope = viewModelScope,
            projectUrl = BuildConfig.SUPABASE_URL,
            apiKey = BuildConfig.SUPABASE_KEY,
            deviceId = deviceId,
            listener = object : SyncManager.Listener {
                override fun onHistory(result: Result<List<Stroke>>) = applyHistory(result)
                override fun onRemoteStroke(stroke: Stroke) = applyRemoteStroke(stroke)
                override fun onRemoteUndo(strokeId: String) = applyRemoteUndo(strokeId)
                override fun onRemoteClear() = applyRemoteClear()
                override fun onPeerState(strokes: List<Stroke>) = mergePeerState(strokes)

                override fun onSyncRequested() {
                    syncManager.sendState(
                        drawing.strokes,
                        drawing.canvasWidth,
                        drawing.canvasHeight
                    )
                }

                override fun onStatus(status: SyncStatus) {
                    syncStatus = status
                    if (status == SyncStatus.Connected) {
                        loadMessages()
                        retryPendingStrokes()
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
    }

    fun commitStroke(stroke: Stroke, canvasWidth: Int, canvasHeight: Int) {
        val identified = stroke.copy(
            id = UUID.randomUUID().toString(),
            sender = deviceId,
            createdAt = System.currentTimeMillis()
        )
        val today = LocalDate.now().toString()
        val markerDay = drawing.strokes.lastOrNull { it.tool == "day_marker" }?.dayKey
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
            drawing.strokes.any { it.tool != "day_marker" }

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
            it.sender == deviceId && it.tool != "day_marker"
        } ?: return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.id == target.id })
        redoStack.addLast(target)
        canRedo = true
        persist()
        clearPending(target.id)
        syncManager.sendUndo(target.id)
    }

    fun redo() {
        val stroke = redoStack.removeLastOrNull() ?: return
        drawing = drawing.copy(
            strokes = (drawing.strokes + stroke).sortedBy { it.createdAt }
        )
        canRedo = redoStack.isNotEmpty()
        persist()
        sendLocalStroke(stroke)
    }

    fun clear() {
        clearRedo()
        val hasContent = drawing.strokes.any { it.tool != "day_marker" }
        if (!hasContent) return

        val marker = drawing.strokes.lastOrNull { it.tool == "day_marker" }
        drawing = Drawing(
            canvasWidth = drawing.canvasWidth,
            canvasHeight = drawing.canvasHeight,
            strokes = listOfNotNull(marker)
        )
        persist()
        clearAllPending()
        syncManager.sendClear()
        marker?.let { sendLocalStroke(it) }
    }

    fun connectRoom(code: String) {
        val normalized = code.trim().uppercase().take(8)
        roomCode = normalized.ifBlank { null }
        preferences.edit().putString("room_code", roomCode).apply()
        loadPending(roomCode)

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

    fun render(drawing: Drawing, width: Int, height: Int) =
        repository.renderToBitmap(drawing, width, height)

    fun renderContent(drawing: Drawing) = repository.renderContent(drawing)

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
        syncManager.reconnectNow()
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

    private fun pendingKey(room: String): String = "pending_strokes_$room"

    private fun pendingDayKey(room: String): String = "pending_day_reset_$room"

    private fun isPendingDayResetMarker(stroke: Stroke): Boolean {
        if (stroke.tool != "day_marker") return false
        val code = roomCode ?: return false
        return preferences.getString(pendingDayKey(code), null) == stroke.id
    }

    private fun loadPending(room: String?) {
        pendingUploads.clear()
        val code = room?.takeIf { it.isNotBlank() } ?: return
        pendingUploads += preferences.getStringSet(pendingKey(code), emptySet()) ?: emptySet()
    }

    private fun savePending() {
        val code = roomCode?.takeIf { it.isNotBlank() } ?: return
        preferences.edit()
            .putStringSet(pendingKey(code), pendingUploads.toSet())
            .apply()
    }

    private fun markPending(id: String) {
        if (roomCode == null) return
        if (pendingUploads.add(id)) savePending()
    }

    private fun clearPending(id: String) {
        if (pendingUploads.remove(id)) savePending()
    }

    private fun clearAllPending() {
        if (pendingUploads.isEmpty()) return
        pendingUploads.clear()
        savePending()
    }

    /**
     * Envía un trazo propio y lo mantiene marcado hasta que Supabase confirma
     * que lo guardó. Si la red falla, no se descarta al reconectar.
     */
    private fun sendLocalStroke(stroke: Stroke) {
        markPending(stroke.id)
        syncManager.sendStroke(stroke) { ok ->
            if (ok) {
                clearPending(stroke.id)
            } else {
                retryPending(stroke, 5_000)
            }
        }
    }

    private fun sendStartDay(marker: Stroke) {
        markPending(marker.id)
        syncManager.startDay(marker) { ok ->
            if (ok) {
                clearPending(marker.id)
                val code = roomCode
                if (code != null) {
                    preferences.edit().remove(pendingDayKey(code)).apply()
                }
                val today = LocalDate.now().toString()
                if (drawing.strokes.lastOrNull { it.tool == "day_marker" }?.dayKey == today) {
                    drawing.strokes
                        .filter { it.tool != "day_marker" }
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
            val code = roomCode ?: return@launch
            if (preferences.getString(pendingDayKey(code), null) != marker.id) {
                return@launch
            }
            val current = drawing.strokes.lastOrNull { it.tool == "day_marker" }
            if (current?.id != marker.id) return@launch
            sendStartDay(current)
        }
    }

    private fun resumePendingDayReset() {
        val code = roomCode ?: return
        val markerId = preferences.getString(pendingDayKey(code), null) ?: return
        val today = LocalDate.now().toString()
        val marker = drawing.strokes.lastOrNull {
            it.tool == "day_marker" && it.dayKey == today
        }
        if (marker == null || marker.id != markerId) {
            preferences.edit().remove(pendingDayKey(code)).apply()
            return
        }
        sendStartDay(marker)
    }

    private fun retryPending(stroke: Stroke, delayMs: Long) {
        viewModelScope.launch {
            delay(delayMs)
            if (stroke.id !in pendingUploads) return@launch
            syncManager.persistStroke(stroke) { ok ->
                if (ok) {
                    clearPending(stroke.id)
                } else {
                    retryPending(stroke, (delayMs * 2).coerceAtMost(60_000))
                }
            }
        }
    }

    private fun retryPendingStrokes() {
        val code = roomCode ?: return
        if (preferences.getString(pendingDayKey(code), null) != null) {
            resumePendingDayReset()
            return
        }
        val localIds = drawing.strokes.map { it.id }.toSet()
        pendingUploads.retainAll(localIds)
        savePending()
        drawing.strokes
            .filter { it.id in pendingUploads }
            .forEach { stroke ->
                syncManager.persistStroke(stroke) { ok ->
                    if (ok) {
                        clearPending(stroke.id)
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
        val crop = wallpaperCrop
        return if (crop != null) {
            repository.renderCroppedToBitmap(drawing, width, height, crop)
        } else {
            repository.renderToBitmap(drawing, width, height)
        }
    }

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
                    val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)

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
                        sender = deviceId,
                        createdAt = System.currentTimeMillis(),
                        tool = if (asBackground) "background" else "image",
                        imageBase64 = base64,
                        imageScale = scale,
                        imageOffsetX = storedOffsetX,
                        imageOffsetY = storedOffsetY
                    )
                    val previous = if (asBackground) {
                        drawing.strokes.filter { it.tool == "background" }
                    } else {
                        emptyList()
                    }
                    val baseStrokes = if (asBackground) {
                        drawing.strokes.filterNot { it.tool == "background" }
                    } else {
                        drawing.strokes
                    }

                    drawing = drawing.copy(
                        strokes = baseStrokes + layer,
                        canvasWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else canvasWidth,
                        canvasHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else canvasHeight
                    )
                    persist()
                    previous to layer
                }.getOrNull()
            }
            if (result != null) {
                result.first.forEach {
                    clearPending(it.id)
                    syncManager.sendUndo(it.id)
                }
                sendLocalStroke(result.second)
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun removeBackgroundPhoto() {
        val backgrounds = drawing.strokes.filter { it.tool == "background" }
        if (backgrounds.isEmpty()) return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.tool == "background" })
        persist()
        backgrounds.forEach {
            clearPending(it.id)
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
            sender = deviceId,
            createdAt = System.currentTimeMillis(),
            tool = "background_color",
            colorArgb = normalized
        )
        val previous = drawing.strokes.filter { it.tool == "background_color" }
        drawing = drawing.copy(
            strokes = drawing.strokes.filterNot { it.tool == "background_color" } + stroke
        )
        previous.forEach {
            clearPending(it.id)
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
        val marker = drawing.strokes.lastOrNull { it.tool == "day_marker" }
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
            it.tool == "day_marker" || it.createdAt < startOfToday
        }
        val newStrokes = snapshot.strokes.filter {
            it.tool != "day_marker" && it.createdAt >= startOfToday
        }
        val oldSnapshot = snapshot.copy(strokes = oldStrokes)
        archiveSnapshot(markerDay, oldSnapshot)

        val newMarker = dayMarker(today)
        drawing = drawing.copy(strokes = listOf(newMarker) + newStrokes)
        val keepPending = (newStrokes.map { it.id } + newMarker.id).toSet()
        pendingUploads.retainAll(keepPending)
        val code = roomCode
        if (code != null) {
            preferences.edit().putString(pendingDayKey(code), newMarker.id).apply()
        }
        newStrokes.forEach { markPending(it.id) }
        savePending()
        persist()
        sendStartDay(newMarker)
    }

    /** Archiva un dibujo de un día anterior si este teléfono aún conserva la copia. */
    private fun archivePastDay(snapshot: Drawing) {
        val markerDay = snapshot.strokes
            .lastOrNull { it.tool == "day_marker" }
            ?.dayKey
            ?: return
        if (markerDay == LocalDate.now().toString()) return
        viewModelScope.launch { archiveSnapshot(markerDay, snapshot) }
    }

    private suspend fun archiveSnapshot(day: String, snapshot: Drawing) {
        val hasContent = snapshot.strokes.any {
            it.tool != "day_marker" && it.tool != "background_color"
        }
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
        val remote = runCatching { api.fetchHistory() }
            .onFailure { Log.w("PaoHistory", "No se pudo cargar el historial remoto", it) }
            .getOrNull()
            ?: return

        withContext(Dispatchers.IO) {
            remote.forEach { record ->
                runCatching { historyRepository.import(record.day, record.payload) }
                    .onFailure {
                        Log.w("PaoHistory", "No se pudo importar el historial de ${record.day}", it)
                    }
            }
        }

        val remoteDays = remote.map { it.day }.toSet()
        val local = withContext(Dispatchers.IO) { historyRepository.localDrawings() }
        val author = authorId
        local.filter { (day, _) -> day !in remoteDays }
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
            sender = deviceId,
            createdAt = createdAt,
            tool = "day_marker",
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

            val remoteIds = remote.map { it.id }.toSet()
            if (remoteIds.isNotEmpty() && pendingUploads.removeAll(remoteIds)) {
                savePending()
            }

            if (remote.isEmpty()) {
                if (initialized) {
                    val localIds = drawing.strokes.map { it.id }.toSet()
                    pendingUploads.retainAll(localIds)
                    val keep = drawing.strokes.filter { it.id in pendingUploads }
                    if (keep.isNotEmpty()) {
                        // No se pierde lo que aún no había llegado a Supabase.
                        drawing = drawing.copy(strokes = keep)
                        persist()
                        keep.filterNot { isPendingDayResetMarker(it) }
                            .forEach { sendLocalStroke(it) }
                    } else if (drawing.strokes.isNotEmpty()) {
                        // La sala fue limpiada: el servidor manda.
                        drawing = Drawing(
                            canvasWidth = drawing.canvasWidth,
                            canvasHeight = drawing.canvasHeight
                        )
                        persist()
                    }
                } else {
                    // Primera vez en esta sala: comparte el dibujo local.
                    drawing.strokes.forEach { sendLocalStroke(it) }
                    preferences.edit()
                        .putBoolean("room_initialized_$code", true)
                        .apply()
                }
                return@onSuccess
            }

            preferences.edit()
                .putBoolean("room_initialized_$code", true)
                .apply()

            val cutoff = System.currentTimeMillis() - 10_000
            // Conserva los trazos propios pendientes de subir y los recientes.
            val pending = drawing.strokes.filter {
                it.id !in remoteIds &&
                    (it.id in pendingUploads || it.createdAt > cutoff) &&
                    !isPendingDayResetMarker(it)
            }

            val merged = (remote + pending).sortedBy { it.createdAt }
            if (merged != drawing.strokes) {
                drawing = drawing.copy(strokes = merged)
                persist()
            }
            pending.forEach { sendLocalStroke(it) }
        }.onFailure {
            persistenceAvailable = false
            Log.w("PaoSync", "No se pudo cargar el historial de la sala", it)
        }
        ensureToday()
    }

    private fun applyRemoteStroke(stroke: Stroke) {
        if (drawing.strokes.any { it.id == stroke.id }) return
        if (stroke.tool == "day_marker") {
            val currentDay = drawing.strokes.lastOrNull { it.tool == "day_marker" }?.dayKey
            val newDay = stroke.dayKey
            if (newDay != null && (currentDay == null || newDay > currentDay)) {
                val startOfToday = runCatching {
                    LocalDate.now()
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                }.getOrDefault(stroke.createdAt)
                val keep = drawing.strokes.filter {
                    it.tool != "day_marker" && it.createdAt >= startOfToday
                }
                val oldStrokes = drawing.strokes.filter {
                    it.tool == "day_marker" || it.createdAt < startOfToday
                }
                archivePastDay(drawing.copy(strokes = oldStrokes))
                oldStrokes.filter { it.tool != "day_marker" }.forEach {
                    clearPending(it.id)
                    syncManager.sendUndo(it.id)
                }
                pendingUploads.retainAll(keep.map { it.id }.toSet())
                savePending()
                drawing = drawing.copy(strokes = listOf(stroke) + keep)
                persist()
                keep.forEach { sendLocalStroke(it) }
                return
            }
            if (newDay != null && currentDay != null && newDay < currentDay) {
                return
            }
        }
        clearRedo()
        drawing = drawing.copy(
            strokes = (drawing.strokes + stroke).sortedBy { it.createdAt }
        )
        persist()
    }

    private fun applyRemoteUndo(strokeId: String) {
        clearPending(strokeId)
        if (drawing.strokes.none { it.id == strokeId }) return
        clearRedo()
        drawing = drawing.copy(
            strokes = drawing.strokes.filterNot { it.id == strokeId }
        )
        persist()
    }

    private fun applyRemoteClear() {
        archivePastDay(drawing)
        clearRedo()
        val localIds = drawing.strokes.map { it.id }.toSet()
        pendingUploads.retainAll(localIds)
        val keep = drawing.strokes.filter { it.id in pendingUploads }
        if (keep.isEmpty()) {
            clearAllPending()
            if (drawing.strokes.isEmpty()) return
            drawing = Drawing(
                canvasWidth = drawing.canvasWidth,
                canvasHeight = drawing.canvasHeight
            )
            persist()
        } else {
            // No borres trazos propios que aún no habían llegado a Supabase.
            drawing = drawing.copy(strokes = keep)
            persist()
            keep.filterNot { isPendingDayResetMarker(it) }
                .forEach { sendLocalStroke(it) }
        }
    }

    private fun mergePeerState(strokes: List<Stroke>) {
        if (strokes.isEmpty()) return
        val localIds = drawing.strokes.map { it.id }.toSet()
        val incoming = strokes.filter { it.id !in localIds }
        if (incoming.isEmpty()) return

        clearRedo()
        drawing = drawing.copy(
            strokes = (drawing.strokes + incoming).sortedBy { it.createdAt }
        )
        persist()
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
