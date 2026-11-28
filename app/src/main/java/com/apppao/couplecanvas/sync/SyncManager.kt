package com.apppao.couplecanvas.sync

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.apppao.couplecanvas.model.Stroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

class SyncManager(
    private val scope: CoroutineScope,
    private val projectUrl: String,
    private val apiKey: String,
    private val deviceId: String,
    private val listener: Listener
) {
    interface Listener {
        fun onHistory(result: Result<List<Stroke>>)
        fun onRemoteStroke(stroke: Stroke)
        fun onRemoteUndo(strokeId: String)
        fun onRemoteClear()
        fun onPeerState(strokes: List<Stroke>)
        fun onSyncRequested()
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
    private var historyJob: Job? = null
    private var hasConnected = false

    // Un solo escritor en orden: evita que un "limpiar" pise un trazo recién
    // escrito o que un trazo viejo llegue después del reinicio diario.
    private val writes = Channel<WriteRequest>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (request in writes) {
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
                        runCatching { request.api.deleteStroke(request.id) }
                            .onFailure {
                                Log.w("PaoSync", "No se pudo borrar el trazo", it)
                            }
                    }

                    is WriteRequest.Clear -> {
                        runCatching { request.api.clearRoom() }
                            .onFailure {
                                Log.w("PaoSync", "No se pudo limpiar la sala", it)
                            }
                    }

                    is WriteRequest.StartDay -> {
                        val ok = runCatching { request.api.startDay(request.marker) }
                            .onFailure {
                                Log.w("PaoSync", "No se pudo iniciar el día", it)
                            }
                            .isSuccess
                        if (ok) {
                            // El marcador se avisa al otro teléfono solo cuando
                            // Supabase ya limpió la sala; así no sube trazos
                            // nuevos antes de la limpieza.
                            main.post {
                                realtime?.send(
                                    SyncMessage(type = "stroke", stroke = request.marker)
                                )
                            }
                        }
                        request.onResult?.let { callback ->
                            main.post { callback(ok) }
                        }
                    }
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
        hasConnected = false

        val newApi = SupabaseApi(projectUrl, apiKey, normalized)
        api = newApi

        realtime = SupabaseRealtime(
            projectUrl = projectUrl,
            apiKey = apiKey,
            roomCode = normalized,
            deviceId = deviceId,
            onMessage = ::handleMessage,
            onStatus = { status ->
                main.post {
                    listener.onStatus(status)
                    if (status == SyncStatus.Connected) {
                        if (hasConnected) refreshHistory()
                        hasConnected = true
                    }
                }
            }
        ).also { it.connect() }

        historyJob = scope.launch(Dispatchers.IO) {
            val result = runCatching { newApi.fetchStrokes() }
            main.post { listener.onHistory(result) }
        }
    }

    private fun refreshHistory() {
        val currentApi = api ?: return
        historyJob?.cancel()
        historyJob = scope.launch(Dispatchers.IO) {
            val result = runCatching { currentApi.fetchStrokes() }
            main.post { listener.onHistory(result) }
        }
    }

    fun disconnect() {
        historyJob?.cancel()
        historyJob = null
        realtime?.disconnect()
        realtime = null
        api = null
        room = null
        hasConnected = false
        main.post { listener.onStatus(SyncStatus.Disconnected) }
    }

    fun sendStroke(stroke: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        realtime?.send(SyncMessage(type = "stroke", stroke = stroke))
        persistStroke(stroke, onResult)
    }

    fun persistStroke(stroke: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        val current = api
        if (current == null) {
            onResult?.let { callback -> main.post { callback(false) } }
            return
        }
        writes.trySend(WriteRequest.Add(current, stroke, onResult))
    }

    fun sendUndo(strokeId: String) {
        realtime?.send(SyncMessage(type = "undo", strokeId = strokeId))
        val current = api ?: return
        writes.trySend(WriteRequest.Delete(current, strokeId))
    }

    fun sendClear() {
        realtime?.send(SyncMessage(type = "clear"))
        val current = api ?: return
        writes.trySend(WriteRequest.Clear(current))
    }

    fun startDay(marker: Stroke, onResult: ((Boolean) -> Unit)? = null) {
        val current = api
        if (current == null) {
            onResult?.let { callback -> main.post { callback(false) } }
            return
        }
        writes.trySend(WriteRequest.StartDay(current, marker, onResult))
    }

    fun sendState(strokes: List<Stroke>, canvasWidth: Int, canvasHeight: Int) {
        realtime?.sendState(strokes, canvasWidth, canvasHeight)
    }

    fun reconnectNow() {
        val current = room ?: return
        historyJob?.cancel()
        historyJob = null
        realtime?.disconnect()
        realtime = null
        api = null
        room = null
        connect(current)
    }

    private fun handleMessage(message: SyncMessage) {
        main.post {
            when (message.type) {
                "stroke" -> message.stroke?.let(listener::onRemoteStroke)
                "undo" -> message.strokeId?.let(listener::onRemoteUndo)
                "clear" -> listener.onRemoteClear()
                "sync_request" -> listener.onSyncRequested()
                "sync_state" -> message.strokes?.let(listener::onPeerState)
            }
        }
    }
}
