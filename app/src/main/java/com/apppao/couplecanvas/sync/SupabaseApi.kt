package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.HistoryRecord
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.TitleMessage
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

    suspend fun addStroke(stroke: Stroke) {
        postRpc(
            "pao_add_stroke",
            buildJsonObject {
                put("p_room", room)
                put("p_id", stroke.id)
                put("p_sender", stroke.sender)
                put("p_payload", json.encodeToJsonElement(Stroke.serializer(), stroke))
                put("p_created_at", stroke.createdAt)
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
        postRpc(
            "pao_save_history",
            buildJsonObject {
                put("p_room", room)
                put("p_day", record.day)
                put("p_author", record.author)
                put("p_payload", json.encodeToJsonElement(Drawing.serializer(), record.payload))
                put("p_created_at", record.createdAt)
            }
        )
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
