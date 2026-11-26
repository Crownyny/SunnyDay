package com.apppao.couplecanvas

import android.app.Application
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apppao.couplecanvas.data.DrawingRepository
import com.apppao.couplecanvas.data.GallerySaver
import com.apppao.couplecanvas.data.notifyDrawingUpdated
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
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

class PaoViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DrawingRepository(application)
    private val preferences = application.getSharedPreferences(
        "pao_preferences",
        android.content.Context.MODE_PRIVATE
    )

    private val deviceId: String = preferences.getString("device_id", null)
        ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("device_id", it).apply()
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

    private val redoStack = ArrayDeque<Stroke>()
    private var wallpaperJob: Job? = null

    private var persistJob: Job? = null
    private val persistMutex = Mutex()

    private lateinit var syncManager: SyncManager

    init {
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
                }
            }
        )

        if (drawing != initialDrawing) {
            persist()
        }
        roomCode?.takeIf { it.isNotBlank() }?.let { syncManager.connect(it) }
    }

    fun commitStroke(stroke: Stroke, canvasWidth: Int, canvasHeight: Int) {
        clearRedo()
        val identified = stroke.copy(
            id = UUID.randomUUID().toString(),
            sender = deviceId,
            createdAt = System.currentTimeMillis()
        )
        drawing = drawing.copy(
            strokes = drawing.strokes + identified,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight
        )
        persist()
        syncManager.sendStroke(identified)
    }

    fun undo() {
        val target = drawing.strokes.lastOrNull { it.sender == deviceId } ?: return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.id == target.id })
        redoStack.addLast(target)
        canRedo = true
        persist()
        syncManager.sendUndo(target.id)
    }

    fun redo() {
        val stroke = redoStack.removeLastOrNull() ?: return
        drawing = drawing.copy(
            strokes = (drawing.strokes + stroke).sortedBy { it.createdAt }
        )
        canRedo = redoStack.isNotEmpty()
        persist()
        syncManager.sendStroke(stroke)
    }

    fun clear() {
        clearRedo()
        if (drawing.strokes.isEmpty()) return
        drawing = Drawing(
            canvasWidth = drawing.canvasWidth,
            canvasHeight = drawing.canvasHeight
        )
        persist()
        syncManager.sendClear()
    }

    fun connectRoom(code: String) {
        val normalized = code.trim().uppercase().take(8)
        roomCode = normalized.ifBlank { null }
        preferences.edit().putString("room_code", roomCode).apply()

        val current = roomCode
        if (current != null) {
            syncStatus = SyncStatus.Connecting
            syncManager.connect(current)
        } else {
            syncManager.disconnect()
        }
    }

    fun newRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = (1..8).map { alphabet.random() }.joinToString("")
        connectRoom(code)
        return code
    }

    fun render(drawing: Drawing, width: Int, height: Int) =
        repository.renderToBitmap(drawing, width, height)

    fun saveNow() {
        persist()
    }

    fun refreshSync() {
        if (roomCode == null) return
        syncManager.reconnectNow()
    }

    fun setAsWallpaper(target: WallpaperTarget, onDone: (Boolean) -> Unit) {
        wallpaperTarget = target
        preferences.edit().putString("wallpaper_target", target.key).apply()
        applyWallpaper(target, onDone)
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
                    val bitmap = repository.renderToBitmap(
                        drawing,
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
                val bitmap = repository.renderToBitmap(
                    drawing,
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
        uri: Uri,
        canvasWidth: Int,
        canvasHeight: Int,
        onResult: (Boolean) -> Unit
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = loadScaledBitmap(app, uri)
                        ?: error("No se pudo leer la foto")
                    val output = ByteArrayOutputStream()
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 75, output)) {
                        error("No se pudo comprimir la foto")
                    }
                    bitmap.recycle()
                    val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)

                    val background = Stroke(
                        id = UUID.randomUUID().toString(),
                        sender = deviceId,
                        createdAt = System.currentTimeMillis(),
                        tool = "background",
                        imageBase64 = base64
                    )
                    val previous = drawing.strokes.filter { it.tool == "background" }
                    drawing = drawing.copy(
                        strokes = drawing.strokes.filterNot { it.tool == "background" } + background,
                        canvasWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else canvasWidth,
                        canvasHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else canvasHeight
                    )
                    previous.forEach { syncManager.sendUndo(it.id) }
                    persist()
                    syncManager.sendStroke(background)
                    true
                }.getOrDefault(false)
            }
            onResult(ok)
        }
    }

    fun removeBackgroundPhoto() {
        val backgrounds = drawing.strokes.filter { it.tool == "background" }
        if (backgrounds.isEmpty()) return
        drawing = drawing.copy(strokes = drawing.strokes.filterNot { it.tool == "background" })
        persist()
        backgrounds.forEach { syncManager.sendUndo(it.id) }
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
        previous.forEach { syncManager.sendUndo(it.id) }
        persist()
        syncManager.sendStroke(stroke)
    }

    private fun loadScaledBitmap(app: Application, uri: Uri): Bitmap? {
        val maxDimension = 1024
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(app.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            app.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }?.let { original ->
                val scale = minOf(
                    1f,
                    maxDimension.toFloat() / maxOf(original.width, original.height)
                )
                if (scale < 1f) {
                    val scaled = Bitmap.createScaledBitmap(
                        original,
                        (original.width * scale).toInt().coerceAtLeast(1),
                        (original.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    original.recycle()
                    scaled
                } else {
                    original
                }
            }
        }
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
        result.onSuccess { remote ->
            clearRedo()
            persistenceAvailable = true
            val code = roomCode ?: return@onSuccess
            val initialized = preferences.getBoolean("room_initialized_$code", false)

            if (remote.isEmpty()) {
                if (initialized) {
                    // La sala fue limpiada: el servidor manda y se vacía lo local.
                    if (drawing.strokes.isNotEmpty()) {
                        drawing = Drawing(
                            canvasWidth = drawing.canvasWidth,
                            canvasHeight = drawing.canvasHeight
                        )
                        persist()
                    }
                } else {
                    // Primera vez en esta sala: comparte el dibujo local.
                    drawing.strokes.forEach { syncManager.persistStroke(it) }
                    preferences.edit()
                        .putBoolean("room_initialized_$code", true)
                        .apply()
                }
                return@onSuccess
            }

            preferences.edit()
                .putBoolean("room_initialized_$code", true)
                .apply()

            val remoteIds = remote.map { it.id }.toSet()
            val cutoff = System.currentTimeMillis() - 5_000
            // Conserva solo trazos locales recientes que aún no llegaron al servidor.
            val pending = drawing.strokes.filter {
                it.id !in remoteIds && it.createdAt > cutoff
            }

            val merged = (remote + pending).sortedBy { it.createdAt }
            if (merged != drawing.strokes) {
                drawing = drawing.copy(strokes = merged)
                persist()
            }
            pending.forEach { syncManager.persistStroke(it) }
        }.onFailure {
            persistenceAvailable = false
            Log.w("PaoSync", "No se pudo cargar el historial de la sala", it)
        }
    }

    private fun applyRemoteStroke(stroke: Stroke) {
        if (drawing.strokes.any { it.id == stroke.id }) return
        clearRedo()
        drawing = drawing.copy(
            strokes = (drawing.strokes + stroke).sortedBy { it.createdAt }
        )
        persist()
    }

    private fun applyRemoteUndo(strokeId: String) {
        if (drawing.strokes.none { it.id == strokeId }) return
        clearRedo()
        drawing = drawing.copy(
            strokes = drawing.strokes.filterNot { it.id == strokeId }
        )
        persist()
    }

    private fun applyRemoteClear() {
        clearRedo()
        if (drawing.strokes.isEmpty()) return
        drawing = Drawing(
            canvasWidth = drawing.canvasWidth,
            canvasHeight = drawing.canvasHeight
        )
        persist()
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
