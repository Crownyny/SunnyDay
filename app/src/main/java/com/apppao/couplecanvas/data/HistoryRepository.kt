package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isContent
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
        return drawingRepository.renderToBitmap(drawing, width, height)
    }

    companion object {
        private val lock = Any()
    }
}
