package com.apppao.couplecanvas.worker

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.apppao.couplecanvas.BuildConfig
import com.apppao.couplecanvas.data.DrawingRepository
import com.apppao.couplecanvas.data.HistoryRepository
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.HistoryRecord
import com.apppao.couplecanvas.model.isDayMarker
import com.apppao.couplecanvas.sync.SupabaseApi
import com.apppao.couplecanvas.widget.PaoWidgetProvider
import java.time.LocalDate

/**
 * Trabajo periódico: mantiene el widget al día y sube a Supabase el historial
 * del día anterior aunque la app esté cerrada.
 */
class PaoBackgroundWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        PaoWidgetProvider.updateAll(app)

        val prefs = app.getSharedPreferences("pao_preferences", Context.MODE_PRIVATE)
        val room = prefs.getString("room_code", null)?.takeIf { it.isNotBlank() }
            ?: return Result.success()
        val repository = DrawingRepository(app)
        val history = HistoryRepository(app, repository)
        val drawing = repository.load()
        val markerDay = drawing.strokes.lastOrNull { it.isDayMarker }?.dayKey
        val today = LocalDate.now().toString()
        val api = SupabaseApi(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, room)
        val author = authorId(prefs)

        val remoteDays = runCatching { api.fetchHistoryDays() }.getOrNull()

        if (markerDay != null && markerDay != today) {
            runCatching { history.archive(markerDay, drawing) }
        }

        val pending = mutableListOf<Pair<String, Drawing>>()
        if (markerDay != null &&
            markerDay != today &&
            (remoteDays == null || markerDay !in remoteDays)
        ) {
            pending += markerDay to drawing
        }
        if (remoteDays != null) {
            val local = history.localDrawings()
            pending += local.filter { (day, _) ->
                day !in remoteDays && pending.none { it.first == day }
            }
        }

        pending.forEach { (day, payload) ->
            runCatching {
                api.saveHistory(
                    HistoryRecord(
                        day = day,
                        author = author,
                        payload = payload,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }.onFailure {
                Log.w("PaoHistory", "No se pudo subir el historial de $day", it)
            }
        }

        return Result.success()
    }

    private fun authorId(prefs: SharedPreferences): String {
        val deviceId = prefs.getString("device_id", null) ?: "background"
        return if (prefs.getString("profile", null) == "yo") "phone-1" else deviceId
    }
}
