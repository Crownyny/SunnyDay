package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isContent
import com.apppao.couplecanvas.model.isTool
import kotlinx.serialization.json.Json
import java.io.File

data class HistoryEntry(
    val day: String,
    val file: File,
    val modifiedAt: Long
)

/** Guarda una imagen y los trazos de cada día anterior en filesDir/history. */
class HistoryRepository(
    private val context: Context,
    private val drawingRepository: DrawingRepository
) {
    private val directory = File(context.filesDir, "history").apply { mkdirs() }
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val validDay = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun archive(day: String, drawing: Drawing) {
        synchronized(lock) {
            if (!validDay.matches(day)) return
            if (!hasContent(drawing)) return

            val target = File(directory, "$day.png")
            val payload = File(directory, "$day.json")

            // El JSON permite subir el historial a Supabase aunque el PNG ya exista.
            if (!payload.exists()) {
                runCatching {
                    payload.writeText(json.encodeToString(Drawing.serializer(), drawing))
                }
            }

            if (target.exists()) return

            val bitmap = render(drawing)
            target.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            bitmap.recycle()
        }
    }

    /**
     * Re-genera una vez los PNG del historial a partir de los JSON guardados.
     *
     * Motivo: antes se rasterizaba solo la página, así que los trazos dibujados
     * en el margen (con zoom/paneo) quedaban recortados y el historial parecía
     * un zoom. Los días que tienen JSON se reconstruyen completos; los que solo
     * tienen PNG se dejan intactos.
     */
    fun repairRendersOnce(version: Int) {
        val prefs = context.getSharedPreferences("pao_preferences", Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_RENDER_VERSION, 0) >= version) return
        synchronized(lock) {
            directory.listFiles { file -> file.isFile && file.extension == "json" }
                ?.forEach { payload ->
                    val day = payload.nameWithoutExtension
                    if (!validDay.matches(day)) return@forEach
                    val drawing = runCatching {
                        json.decodeFromString(Drawing.serializer(), payload.readText())
                    }.getOrNull() ?: return@forEach
                    if (!hasContent(drawing)) return@forEach
                    // Sin el base64 de una imagen, re-renderizar la perdería:
                    // mejor conservar el PNG que ya existe.
                    val imageWithoutData = drawing.strokes.any { stroke ->
                        (stroke.isTool(StrokeTool.Background) ||
                            stroke.isTool(StrokeTool.Image)) &&
                            stroke.imageBase64 == null
                    }
                    if (imageWithoutData) return@forEach
                    runCatching {
                        val bitmap = render(drawing)
                        File(directory, "$day.png").outputStream().use { output ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                        }
                        bitmap.recycle()
                    }
                }
            prefs.edit().putInt(KEY_RENDER_VERSION, version).apply()
        }
    }

    /** Importa un historial que vino de la nube, si aún no está en este teléfono. */
    fun import(day: String, drawing: Drawing) {
        synchronized(lock) {
            if (!validDay.matches(day)) return
            if (!hasContent(drawing)) return

            val target = File(directory, "$day.png")
            val payload = File(directory, "$day.json")
            if (!payload.exists()) {
                runCatching {
                    payload.writeText(json.encodeToString(Drawing.serializer(), drawing))
                }
            }
            if (target.exists()) return

            val bitmap = render(drawing)
            target.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            bitmap.recycle()
        }
    }

    /** Carga los trazos de un día concreto (para exportar su time-lapse). */
    fun drawing(day: String): Drawing? {
        val payload = File(directory, "$day.json")
        if (!payload.exists()) return null
        return runCatching {
            json.decodeFromString(Drawing.serializer(), payload.readText())
        }.getOrNull()
    }

    /** Dibujos locales que todavía pueden subirse a Supabase. */
    fun localDrawings(): List<Pair<String, Drawing>> {
        val payloads = directory.listFiles { file -> file.isFile && file.extension == "json" }
            ?.mapNotNull { file ->
                val day = file.nameWithoutExtension
                if (!validDay.matches(day)) return@mapNotNull null
                val drawing = runCatching {
                    json.decodeFromString(Drawing.serializer(), file.readText())
                }.getOrNull()
                if (drawing == null) null else day to drawing
            }
            ?: emptyList()

        // Los historiales antiguos solo tienen PNG. Se suben como imagen de
        // fondo para poder recuperarlos en el otro teléfono.
        val payloadDays = payloads.map { it.first }.toSet()
        val images = directory.listFiles { file -> file.isFile && file.extension == "png" }
            ?.mapNotNull { file ->
                val day = file.nameWithoutExtension
                if (!validDay.matches(day) || day in payloadDays) return@mapNotNull null
                imageOnlyDrawing(day, file)?.let { day to it }
            }
            ?: emptyList()

        return (payloads + images).sortedByDescending { it.first }
    }

    private fun imageOnlyDrawing(day: String, file: File): Drawing? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val image = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return Drawing(
            strokes = listOf(
                Stroke(
                    id = "history-image-$day",
                    sender = "history",
                    createdAt = file.lastModified(),
                    tool = StrokeTool.Background.key,
                    imageBase64 = image
                )
            ),
            canvasWidth = options.outWidth,
            canvasHeight = options.outHeight
        )
    }

    fun list(): List<HistoryEntry> =
        directory.listFiles { file -> file.isFile && file.extension == "png" }
            ?.sortedByDescending { it.nameWithoutExtension }
            ?.map { HistoryEntry(it.nameWithoutExtension, it, it.lastModified()) }
            ?: emptyList()

    private fun hasContent(drawing: Drawing): Boolean =
        drawing.strokes.any { it.isContent }

    private fun render(drawing: Drawing): Bitmap {
        val metrics = context.resources.displayMetrics
        val width = if (drawing.canvasWidth > 0) drawing.canvasWidth else metrics.widthPixels
        val height = if (drawing.canvasHeight > 0) drawing.canvasHeight else metrics.heightPixels
        // Se rasteriza TODO el contenido, no solo la página: con el margen de
        // dibujo, los trazos fuera de [0..W]×[0..H] se recortaban y el historial
        // parecía un zoom en vez del dibujo completo.
        return drawingRepository.renderContent(
            drawing,
            maxDimension = maxOf(width, height, 1)
        ).bitmap
    }

    companion object {
        private val lock = Any()
        private const val KEY_RENDER_VERSION = "history_render_version"
    }
}
