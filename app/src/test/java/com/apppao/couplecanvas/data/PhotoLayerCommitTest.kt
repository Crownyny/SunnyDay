package com.apppao.couplecanvas.data

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de `commitPhotoLayer`.
 *
 * Regresión cubierta: la capa de foto debe quedar marcada como pendiente en el
 * mismo instante del commit local. Antes se marcaba solo tras subir la imagen a
 * Storage; si la app moría durante esa subida, `MergeEngine` descartaba la capa
 * por no estar ni en el servidor ni en pendientes, perdiendo la foto.
 */
class PhotoLayerCommitTest {

    private fun imageLayer(
        id: String,
        tool: String = StrokeTool.Background.key
    ) = Stroke(
        id = id,
        sender = "me",
        createdAt = 1L,
        tool = tool,
        imageBase64 = "AAAA"
    )

    @Test
    fun `la capa de foto queda marcada como pendiente al commitear`() {
        val commit = commitPhotoLayer(
            drawing = Drawing(),
            layer = imageLayer("nueva"),
            asBackground = true,
            canvasWidth = 100,
            canvasHeight = 200
        )

        // Este es el id que `savePhotoLayer` marca como pendiente antes de subir.
        assertEquals(setOf("nueva"), commit.pendingIds)
        assertEquals(listOf("nueva"), commit.drawing.strokes.map { it.id })
        assertEquals(100, commit.drawing.canvasWidth)
        assertEquals(200, commit.drawing.canvasHeight)
    }

    @Test
    fun `reemplaza el fondo anterior y conserva los demas trazos`() {
        val drawing = Drawing(
            strokes = listOf(
                Stroke(id = "trazo", tool = StrokeTool.Brush.key),
                imageLayer("fondo-viejo")
            ),
            canvasWidth = 50,
            canvasHeight = 60
        )

        val commit = commitPhotoLayer(
            drawing = drawing,
            layer = imageLayer("nueva"),
            asBackground = true,
            // No debe sobrescribir un tablero ya establecido.
            canvasWidth = 999,
            canvasHeight = 999
        )

        assertEquals(listOf("trazo", "nueva"), commit.drawing.strokes.map { it.id })
        assertEquals(listOf("fondo-viejo"), commit.previousBackgroundIds)
        assertEquals(setOf("nueva"), commit.pendingIds)
        assertEquals(50, commit.drawing.canvasWidth)
        assertEquals(60, commit.drawing.canvasHeight)
    }

    @Test
    fun `la imagen encima no quita el fondo y se marca pendiente`() {
        val drawing = Drawing(strokes = listOf(imageLayer("fondo")))

        val commit = commitPhotoLayer(
            drawing = drawing,
            layer = imageLayer("overlay", StrokeTool.Image.key),
            asBackground = false,
            canvasWidth = 10,
            canvasHeight = 20
        )

        assertEquals(listOf("fondo", "overlay"), commit.drawing.strokes.map { it.id })
        assertTrue(commit.previousBackgroundIds.isEmpty())
        assertEquals(setOf("overlay"), commit.pendingIds)
    }
}
