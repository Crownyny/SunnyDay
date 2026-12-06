package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.HistoryRecord
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.TitleMessage
import com.apppao.couplecanvas.model.forSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Cliente REST mínimo para las funciones SQL de Pao.
 * La tabla no es accesible directamente: todo pasa por funciones security definer.
 */
class SupabaseApi(
    projectUrl: String,
    private val apiKey: String,
    private val room: String
) {
    private val baseUrl = projectUrl.trimEnd('/')
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchStrokes(): List<Stroke> = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("p_room", room) }
        val request = requestBuilder("pao_get_strokes")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("pao_get_strokes HTTP ${response.code}: ${response.body?.string()}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(ListSerializer(Stroke.serializer()), text)
            }
        }
    }

    /**
     * Estado actual de la sala con su secuencia de servidor, ordenado por `seq`.
     * Devuelve los trazos con `Stroke.seq` ya asignado (0 si el servidor no lo
     * informa). Sustituye a [fetchStrokes] para el orden definitivo.
     *
     * Si la función `pao_get_strokes_seq` aún no existe (SQL sin ejecutar),
     * cae a [fetchStrokes] sin secuencia para no romper el rollout.
     */
    suspend fun fetchStrokesSeq(): List<Stroke> {
        val body = buildJsonObject { put("p_room", room) }
        val request = requestBuilder("pao_get_strokes_seq")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        val result = withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use null
                if (!response.isSuccessful) {
                    error("pao_get_strokes_seq HTTP ${response.code}: ${response.body?.string()}")
                }
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) {
                    emptyList()
                } else {
                    json.decodeFromString(ListSerializer(SequencedStroke.serializer()), text)
                        .map { it.payload.copy(seq = it.seq) }
                }
            }
        }
        return result ?: fetchStrokes()
    }

    suspend fun addStroke(stroke: Stroke) {
        val sync = stroke.forSync()
        postRpc(
            "pao_add_stroke",
            buildJsonObject {
                put("p_room", room)
                put("p_id", sync.id)
                put("p_sender", sync.sender)
                put("p_payload", json.encodeToJsonElement(Stroke.serializer(), sync))
                put("p_created_at", sync.createdAt)
            }
        )
    }

    suspend fun deleteStroke(strokeId: String) {
        postRpc(
            "pao_delete_stroke",
            buildJsonObject {
                put("p_room", room)
                put("p_id", strokeId)
            }
        )
    }

    suspend fun clearRoom() {
        postRpc(
            "pao_clear_room",
            buildJsonObject { put("p_room", room) }
        )
    }

    suspend fun startDay(marker: Stroke) {
        postRpc(
            "pao_start_day",
            buildJsonObject {
                put("p_room", room)
                put("p_marker", json.encodeToJsonElement(Stroke.serializer(), marker))
            }
        )
    }

    suspend fun fetchHistory(): List<HistoryRecord> = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("p_room", room) }
        val request = requestBuilder("pao_get_history")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("pao_get_history HTTP ${response.code}: ${response.body?.string()}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(ListSerializer(HistoryRecord.serializer()), text)
            }
        }
    }

    suspend fun saveHistory(record: HistoryRecord) {
        // Las imágenes ya subidas a Storage viajan como URL, no como base64.
        val lightPayload = record.payload.copy(
            strokes = record.payload.strokes.map { it.forSync() }
        )
        postRpc(
            "pao_save_history",
            buildJsonObject {
                put("p_room", room)
                put("p_day", record.day)
                put("p_author", record.author)
                put("p_payload", json.encodeToJsonElement(Drawing.serializer(), lightPayload))
                put("p_created_at", record.createdAt)
            }
        )
    }

    /**
     * Sube una imagen al bucket público `pao-images` y devuelve su URL pública.
     * Devuelve `null` si falla (el llamador cae al envío por base64), para no
     * romper la sincronización si el bucket aún no existe.
     */
    suspend fun uploadImage(path: String, bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        val uploadUrl = "$baseUrl/storage/v1/object/pao-images/$path"
        val request = Request.Builder()
            .url(uploadUrl)
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .header("x-upsert", "true")
            .post(bytes.toRequestBody("image/jpeg".toMediaType()))
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    "$baseUrl/storage/v1/object/public/pao-images/$path"
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    suspend fun fetchHistoryDays(): List<String> = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("p_room", room) }
        val request = requestBuilder("pao_get_history_days")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("pao_get_history_days HTTP ${response.code}: ${response.body?.string()}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(ListSerializer(String.serializer()), text)
            }
        }
    }

    suspend fun fetchMessages(): List<TitleMessage> = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("p_room", room) }
        val request = requestBuilder("pao_get_messages")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("pao_get_messages HTTP ${response.code}: ${response.body?.string()}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(ListSerializer(TitleMessage.serializer()), text)
            }
        }
    }

    suspend fun addMessage(message: TitleMessage) {
        postRpc(
            "pao_add_message",
            buildJsonObject {
                put("p_room", room)
                put("p_id", message.id)
                put("p_author", message.author)
                put("p_text", message.text)
                put("p_created_at", message.createdAt)
                put("p_updated_at", message.updatedAt)
            }
        )
    }

    suspend fun updateMessage(
        message: TitleMessage,
        text: String,
        updatedAt: Long,
        author: String
    ) {
        postRpc(
            "pao_update_message",
            buildJsonObject {
                put("p_room", room)
                put("p_id", message.id)
                put("p_author", author)
                put("p_text", text)
                put("p_updated_at", updatedAt)
            }
        )
    }

    suspend fun deleteMessage(message: TitleMessage, author: String) {
        postRpc(
            "pao_delete_message",
            buildJsonObject {
                put("p_room", room)
                put("p_id", message.id)
                put("p_author", author)
            }
        )
    }

    private suspend fun postRpc(name: String, body: JsonObject) = withContext(Dispatchers.IO) {
        val request = requestBuilder(name)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("$name HTTP ${response.code}: ${response.body?.string()}")
            }
        }
    }

    private fun requestBuilder(function: String): Request.Builder =
        Request.Builder()
            .url("$baseUrl/rest/v1/rpc/$function")
            .header("apikey", apiKey)
            .header("Authorization", "Bearer $apiKey")
}

/**
 * Descarga una imagen pública (p. ej. de Supabase Storage) por su URL.
 * Es bloqueante: debe llamarse desde un contexto de IO.
 */
fun downloadImageBytes(url: String): ByteArray? = runCatching {
    val connection = java.net.URL(url).openConnection()
    connection.connectTimeout = 15_000
    connection.readTimeout = 30_000
    connection.getInputStream().use { it.readBytes() }
}.getOrNull()
