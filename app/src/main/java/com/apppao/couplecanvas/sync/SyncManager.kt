package com.apppao.couplecanvas.sync

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.forSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

class SyncManager(
    private val scope: CoroutineScope,
    private val projectUrl: String,
    private val apiKey: String,
    private val peerId: String,
    private val listener: Listener
) {
    interface Listener {
        fun onHistory(result: Result<List<Stroke>>)
        fun onRemoteStroke(stroke: Stroke)
        fun onRemoteUndo(strokeId: String)
        fun onRemoteClear()
        fun onRemoteViewport(viewport: ViewportRect)
        fun onRemoteProfile(name: String, titleStyle: String?, subtitle: String?)
        fun onRemoteCanvas(width: Int, height: Int)
        fun onRemoteHello()
        fun onStatus(status: SyncStatus)
    }

    private sealed interface WriteRequest {
        data class Add(
            val api: SupabaseApi,
            val stroke: Stroke,
            val onResult: ((Boolean) -> Unit)?
        ) : WriteRequest

        data class Delete(val api: SupabaseApi, val id: String) : WriteRequest
        data class Clear(val api: SupabaseApi) : WriteRequest
        data class StartDay(
            val api: SupabaseApi,
            val marker: Stroke,
            val onResult: ((Boolean) -> Unit)?
        ) : WriteRequest
    }

    private val main = Handler(Looper.getMainLooper())
    private var api: SupabaseApi? = null
    private var realtime: SupabaseRealtime? = null
    private var room: String? = null

    // Un solo escritor en orden: evita que un "limpiar" pise un trazo recién
    // escrito o que un trazo viejo llegue después del reinicio diario.
    private val writes = Channel<WriteRequest>(Channel.UNLIMITED)

    // Escrituras encoladas aún no procesadas. El fetch de historial espera a
    // que llegue a 0 para no leer un estado anterior a un "clear"/"undo" y
    // "resucitar" trazos viejos.
    private val pendingWrites = AtomicInteger(0)

    private val historyLoader = HistoryLoader(
        scope = scope,
        fetch = ::fetchHistory,
        onResult = { result ->
            main.post { listener.onHistory(result) }
        }
    )

    private fun enqueue(request: WriteRequest) {
        pendingWrites.incrementAndGet()
        if (writes.trySend(request).isFailure) {
            pendingWrites.decrementAndGet()
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            for (request in writes) {
                try {
                    when (request) {
                        is WriteRequest.Add -> {
                            val ok = runCatching { request.api.addStroke(request.stroke) }
                                .onFailure {
                                    Log.w("PaoSync", "No se pudo guardar el trazo", it)
                                }
                                .isSuccess
                            request.onResult?.let { callback ->
                                main.post { callback(ok) }
                            }
                        }

                        is WriteRequest.Delete -> {
                            for (attempt in 1..3) {
                                val ok = runCatching { request.api.deleteStroke(request.id) }
                                    .onFailure {
                                        Log.w(
                                            "PaoSync",
                                            "No se pudo borrar el trazo (intento $attempt)",
                                            it
                                        )
                                    }
                                    .isSuccess
                                if (ok) break
                                if (attempt < 3) delay(1_000L * attempt)
                            }
                        }

                        is WriteRequest.Clear -> {
                            var ok = false
                            for (attempt in 1..3) {
                                ok = runCatching { request.api.clearRoom() }
                                    .onFailure {
                                        Log.w("PaoSync", "No se pudo limpiar la sala (intento $attempt)", it)
                                    }
                                    .isSuccess
                                if (ok) break
                                if (attempt < 3) delay(1_500L * attempt)
                            }
                        }

                        is WriteRequest.StartDay -> {
                            val ok = runCatching { request.api.startDay(request.marker) }
                                .onFailure {
                                    Log.w("PaoSync", "No se pudo iniciar el día", it)
                                }
                                .isSuccess
                            if (ok) {
                                // El marcador se avisa al otro teléfono solo
                                // cuando Supabase ya limpió la sala; así no sube
                                // trazos nuevos antes de la limpieza.
                                main.post {
                                    realtime?.send(
                                        SyncMessage(
                                            type = SyncMessageType.Stroke.key,
                                            stroke = request.marker
                                        )
                                    )
                                }
                            }
                            request.onResult?.let { callback ->
                                main.post { callback(ok) }
                            }
                        }
                    }
                } finally {
                    // La escritura ya se procesó (con éxito o error).
                    pendingWrites.decrementAndGet()
                }
            }
        }
    }

    fun connect(roomCode: String) {
        val normalized = roomCode.trim().uppercase()
        if (normalized.isBlank()) {
            disconnect()
            return
        }
        if (normalized == room) return

        disconnect()
        room = normalized

        val newApi = SupabaseApi(projectUrl, apiKey, normalized)
        api = newApi

        var wasConnected = false
        var lostConnection = false
        realtime = SupabaseRealtime(
            projectUrl = projectUrl,
            apiKey = apiKey,
            roomCode = normalized,
            peerId = peerId,
            onMessage = ::handleMessage,
            onStatus = { status ->
                if (status == SyncStatus.Connected) {
                    if (lostConnection) {
                        // Tras un corte del WebSocket pueden faltar trazos
                        // emitidos mientras estaba caído: se re-descarga el
                        // estado al recuperar el canal.
                        lostConnection = false
                        historyLoader.load()
                    }
                    wasConnected = true
                } else if (status == SyncStatus.Disconnected && wasConnected) {
                    lostConnection = true
                }
                main.post { listener.onStatus(status) }
            }
        ).also { it.connect() }

        historyLoader.load()
    }

    private suspend fun fetchHistory(): List<Stroke> {
        // Espera a que se procesen las escrituras pendientes (p. ej. un
        // "clear") antes de leer. Si no, el fetch puede devolver el estado
        // anterior y "resucitar" el lienzo viejo.
        var waited = 0L
        while (pendingWrites.get() > 0 && waited < 5_000) {
            delay(50)
            waited += 50
        }
        val current = api ?: error("Sala desconectada")
        return current.fetchStrokesSeq()
    }

    fun disconnect() {
        historyLoader.cancel()
        realtime?.disconnect()
        realtime = null
        api = null
        room = null
        main.post { listener.onStatus(SyncStatus.Disconnected) }
    }

    fun sendStroke(stroke: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        val sync = stroke.forSync()
        realtime?.send(SyncMessage(type = SyncMessageType.Stroke.key, stroke = sync))
        persistStroke(sync, onResult)
    }

    fun persistStroke(stroke: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        val current = api
        if (current == null) {
            onResult?.let { callback -> main.post { callback(false) } }
            return
        }
        enqueue(WriteRequest.Add(current, stroke.forSync(), onResult))
    }

    fun sendUndo(strokeId: String) {
        realtime?.send(SyncMessage(type = SyncMessageType.Undo.key, strokeId = strokeId))
        persistDelete(strokeId)
    }

    /** Marca el borrado en el servidor sin re-broadcast (p. ej. lápida local pendiente). */
    fun persistDelete(strokeId: String) {
        val current = api ?: return
        enqueue(WriteRequest.Delete(current, strokeId))
    }

    fun sendClear() {
        realtime?.send(SyncMessage(type = SyncMessageType.Clear.key))
        val current = api ?: return
        enqueue(WriteRequest.Clear(current))
    }

    /** Envía el encuadre visible; es efímero y no se persiste. */
    fun sendViewport(viewport: ViewportRect) {
        realtime?.send(SyncMessage(type = SyncMessageType.Viewport.key, viewport = viewport))
    }

    /**
     * Saludo de conexión. El otro teléfono lo responde reenviando perfil y
     * página: los broadcasts no se guardan, así que quien ya estaba conectado
     * debe anunciarse cuando la pareja entra al canal.
     */
    fun sendHello() {
        realtime?.send(SyncMessage(type = SyncMessageType.Hello.key))
    }

    /**
     * Comparte el tamaño del espacio de página local. Permite reescalar los
     * trazos antiguos, que no guardan su página de origen.
     */
    fun sendCanvas(width: Int, height: Int) {
        realtime?.send(
            SyncMessage(
                type = SyncMessageType.Canvas.key,
                canvasWidth = width,
                canvasHeight = height
            )
        )
    }

    /** Comparte nombre, estilo y subtítulo propios; la pareja los guarda. */
    fun sendProfile(name: String, titleStyle: String, subtitle: String) {
        realtime?.send(
            SyncMessage(
                type = SyncMessageType.Profile.key,
                name = name,
                titleStyle = titleStyle,
                subtitle = subtitle
            )
        )
    }

    fun startDay(marker: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        val current = api
        if (current == null) {
            onResult?.let { callback -> main.post { callback(false) } }
            return
        }
        enqueue(WriteRequest.StartDay(current, marker, onResult))
    }

    fun reconnectNow() {
        val current = room ?: return
        historyLoader.cancel()
        realtime?.disconnect()
        realtime = null
        api = null
        room = null
        connect(current)
    }

    private fun handleMessage(message: SyncMessage) {
        main.post {
            when (SyncMessageType.fromKey(message.type)) {
                SyncMessageType.Stroke -> message.stroke?.let(listener::onRemoteStroke)
                SyncMessageType.Undo -> message.strokeId?.let(listener::onRemoteUndo)
                SyncMessageType.Clear -> listener.onRemoteClear()
                SyncMessageType.Viewport ->
                    message.viewport?.let(listener::onRemoteViewport)
                SyncMessageType.Profile -> message.name?.let {
                    listener.onRemoteProfile(it, message.titleStyle, message.subtitle)
                }
                SyncMessageType.Canvas -> {
                    val width = message.canvasWidth
                    val height = message.canvasHeight
                    if (width != null && height != null && width > 0 && height > 0) {
                        listener.onRemoteCanvas(width, height)
                    }
                }
                SyncMessageType.Hello -> listener.onRemoteHello()
                else -> Unit
            }
        }
    }
}
