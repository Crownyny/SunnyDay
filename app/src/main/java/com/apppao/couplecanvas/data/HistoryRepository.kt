package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import com.apppao.couplecanvas.model.Drawing
import java.io.File

data class HistoryEntry(
    val day: String,
    val file: File,
    val modifiedAt: Long
)

/** Guarda una imagen por cada día anterior en filesDir/history. */
class HistoryRepository(
    private val context: Context,
    private val drawingRepository: DrawingRepository
) {
    private val directory = File(context.filesDir, "history").apply { mkdirs() }

    fun archive(day: String, drawing: Drawing) {
        val target = File(directory, "$day.png")
        if (target.exists()) return

        val hasContent = drawing.strokes.any {
            it.tool != "day_marker" && it.tool != "background_color"
        }
        if (!hasContent) return

        val metrics = context.resources.displayMetrics
        val width = if (drawing.canvasWidth > 0) drawing.canvasWidth else metrics.widthPixels
        val height = if (drawing.canvasHeight > 0) drawing.canvasHeight else metrics.heightPixels

        val bitmap = drawingRepository.renderToBitmap(drawing, width, height)
        target.outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        bitmap.recycle()
    }

    fun list(): List<HistoryEntry> =
        directory.listFiles { file -> file.isFile && file.extension == "png" }
            ?.sortedByDescending { it.nameWithoutExtension }
            ?.map { HistoryEntry(it.nameWithoutExtension, it, it.lastModified()) }
            ?: emptyList()
}
