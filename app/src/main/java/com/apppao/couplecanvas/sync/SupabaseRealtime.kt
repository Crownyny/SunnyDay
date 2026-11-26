package com.apppao.couplecanvas.sync

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Cliente del protocolo Realtime (Phoenix) de Supabase.
 * Usa canales públicos de broadcast; el nombre del canal incluye el código de sala.
 */
class SupabaseRealtime(
    projectUrl: String,
    apiKey: String,
    roomCode: String,
    private val deviceId: String,
    private val onMessage: (SyncMessage) -> Unit,
    private val onStatus: (SyncStatus) -> Unit
) {
    private val topic = "realtime:pao-$roomCode"
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    private val handler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true }
    private val ref = AtomicInteger(0)

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var closedByUser = false

    @Volatile
    private var connected = false

    @Volatile
    private var lastMessageAt = 0L

    private val reconnectRunnable = Runnable {
        if (!closedByUser) openSocket()
    }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            sendRaw(
                buildJsonObject {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", buildJsonObject {})
                    put("ref", ref.incrementAndGet().toString())
                }
            )

            if (connected) {
                // Eco propio: si el servidor no lo devuelve, el canal está muerto.
                send(SyncMessage(type = "ping"))

                if (now - lastMessageAt > 50_000) {
                    Log.w("PaoRealtime", "Canal sin respuesta; reconectando")
                    forceReconnect()
                    return
                }
            }

            handler.postDelayed(this, 20_000)
        }
    }

    private val wsUrl: String = buildString {
        val wsBase = projectUrl.trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        append(wsBase)
        append("/realtime/v1/websocket?apikey=")
        append(URLEncoder.encode(apiKey, "UTF-8"))
        append("&vsn=1.0.0")
    }

    val isConnected: Boolean get() = connected

    fun connect() {
        closedByUser = false
        openSocket()
    }

    fun reconnectNow() {
        if (closedByUser) return
        forceReconnect()
    }

    fun disconnect() {
        closedByUser = true
        handler.removeCallbacks(heartbeatRunnable)
        handler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "bye")
        socket = null
        connected = false
        handler.post { onStatus(SyncStatus.Disconnected) }
    }

    private fun openSocket() {
        connected = false
        lastMessageAt = System.currentTimeMillis()
        handler.post { onStatus(SyncStatus.Connecting) }
        val request = Request.Builder().url(wsUrl).build()
        socket = client.newWebSocket(request, listener)
    }

    private fun forceReconnect() {
        handler.removeCallbacks(heartbeatRunnable)
        handler.removeCallbacks(reconnectRunnable)
        connected = false
        socket?.cancel()
        socket = null
        if (!closedByUser) {
            handler.post { onStatus(SyncStatus.Connecting) }
            handler.postDelayed(reconnectRunnable, 500)
        }
    }

    private val listener = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            val join = buildJsonObject {
                put("topic", topic)
                put("event", "phx_join")
                put(
                    "payload",
                    buildJsonObject {
                        put(
                            "config",
                            buildJsonObject {
                                put(
                                    "broadcast",
                                    buildJsonObject {
                                        put("ack", false)
                                        put("self", true)
                                    }
                                )
                                put("presence", buildJsonObject { put("key", deviceId) })
                            }
                        )
                    }
                )
                put("ref", ref.incrementAndGet().toString())
            }
            webSocket.send(join.toString())

            handler.removeCallbacks(heartbeatRunnable)
            handler.postDelayed(heartbeatRunnable, 20_000)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            lastMessageAt = System.currentTimeMillis()
            runCatching {
                val root = json.parseToJsonElement(text).jsonObject
                when (root["event"]?.jsonPrimitive?.content) {
                    "phx_reply" -> {
                        val status = root["payload"]
                            ?.jsonObject
                            ?.get("status")
                            ?.jsonPrimitive
                            ?.content
                        if (status == "ok") {
                            connected = true
                            lastMessageAt = System.currentTimeMillis()
                            handler.post { onStatus(SyncStatus.Connected) }
                            // Pide al otro teléfono el estado completo si está en línea.
                            send(SyncMessage(type = "sync_request"))
                        }
                    }

                    "broadcast" -> {
                        val payload = root["payload"]?.jsonObject ?: return@runCatching
                        val inner = payload["payload"]?.jsonObject ?: return@runCatching
                        val message = json.decodeFromJsonElement(
                            SyncMessage.serializer(),
                            inner
                        )
                        // El eco propio sirve como prueba de vida, pero no se procesa.
                        if (message.origin == deviceId) return@runCatching
                        handler.post { onMessage(message) }
                    }
                }
            }.onFailure { Log.w("PaoRealtime", "Mensaje Realtime inválido", it) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            connected = false
            handler.removeCallbacks(heartbeatRunnable)
            Log.w("PaoRealtime", "WebSocket falló", t)
            if (!closedByUser) {
                handler.post { onStatus(SyncStatus.Disconnected) }
                handler.removeCallbacks(reconnectRunnable)
                handler.postDelayed(reconnectRunnable, 3_000)
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            connected = false
            handler.removeCallbacks(heartbeatRunnable)
            if (!closedByUser) {
                handler.post { onStatus(SyncStatus.Disconnected) }
                handler.removeCallbacks(reconnectRunnable)
                handler.postDelayed(reconnectRunnable, 3_000)
            }
        }
    }

    fun send(message: SyncMessage) {
        val outgoing = message.copy(origin = deviceId)
        sendRaw(
            buildJsonObject {
                put("topic", topic)
                put("event", "broadcast")
                put(
                    "payload",
                    buildJsonObject {
                        put("type", "broadcast")
                        put("event", "message")
                        put(
                            "payload",
                            json.encodeToJsonElement(SyncMessage.serializer(), outgoing)
                        )
                    }
                )
                put("ref", ref.incrementAndGet().toString())
            }
        )
    }

    fun sendState(strokes: List<com.apppao.couplecanvas.model.Stroke>, width: Int, height: Int) {
        send(
            SyncMessage(
                type = "sync_state",
                strokes = strokes,
                canvasWidth = width,
                canvasHeight = height
            )
        )
    }

    private fun sendRaw(message: JsonObject) {
        socket?.send(message.toString())
    }
}
