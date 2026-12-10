package com.apppao.couplecanvas.data

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeLapsePlanTest {

    private fun stroke(id: String, tool: String, createdAt: Long, seq: Long = 0L) =
        Stroke(id = id, tool = tool, createdAt = createdAt, seq = seq)

    @Test
    fun separaTrazosBaseDeAnimados() {
        val drawing = Drawing(
            strokes = listOf(
                stroke("bg", StrokeTool.Background.key, 1),
                stroke("bgc", StrokeTool.BackgroundColor.key, 1),
                stroke("day", StrokeTool.DayMarker.key, 1),
                stroke("a", StrokeTool.Brush.key, 2),
                stroke("b", StrokeTool.Emoji.key, 3)
            )
        )
        val model = buildTimeLapseModel(drawing, TimeLapseConfig())
        assertEquals(listOf("bg", "bgc", "day"), model.base.map { it.id })
        assertEquals(listOf("a", "b"), model.animated.map { it.id })
    }

    @Test
    fun ordenaAnimadosPorCreatedAtYDesempataConSeq() {
        val drawing = Drawing(
            strokes = listOf(
                stroke("later", StrokeTool.Brush.key, 100),
                stroke("earlier", StrokeTool.Brush.key, 10),
                stroke("same1", StrokeTool.Brush.key, 50, seq = 1),
                stroke("same2", StrokeTool.Brush.key, 50, seq = 2)
            )
        )
        val model = buildTimeLapseModel(drawing, TimeLapseConfig())
        assertEquals(
            listOf("earlier", "same1", "same2", "later"),
            model.animated.map { it.id }
        )
    }

    @Test
    fun cadaTrazoAnadeUnStepYElFinalMuestraTodo() {
        val drawing = Drawing(
            strokes = (1..5).map { stroke("s$it", StrokeTool.Brush.key, it.toLong()) }
        )
        val config = TimeLapseConfig(holdFramesPerStroke = 12, finalHoldFrames = 45)
        val model = buildTimeLapseModel(drawing, config)

        assertEquals(6, model.steps.size) // 5 trazos + final
        assertEquals((1..5).toList(), model.steps.take(5).map { it.strokeCount })
        assertEquals(5, model.steps.last().strokeCount)
        assertEquals(45, model.steps.last().frames)
        assertEquals(5 * 12 + 45, model.totalFrames)
    }

    @Test
    fun sinTrazosAnimadosSoloQuedaElFinal() {
        val drawing = Drawing(strokes = listOf(stroke("bg", StrokeTool.Background.key, 1)))
        val model = buildTimeLapseModel(drawing, TimeLapseConfig())
        assertTrue(model.animated.isEmpty())
        assertEquals(1, model.steps.size)
        assertEquals(0, model.steps.first().strokeCount)
    }

    @Test
    fun drawingAtConstruyePrefijoCorrecto() {
        val base = stroke("bg", StrokeTool.Background.key, 1)
        val a = stroke("a", StrokeTool.Brush.key, 2)
        val b = stroke("b", StrokeTool.Emoji.key, 3)
        val drawing = Drawing(
            strokes = listOf(base, a, b),
            canvasWidth = 100,
            canvasHeight = 200
        )
        val model = buildTimeLapseModel(drawing, TimeLapseConfig())
        val at1 = model.drawingAt(drawing, 1)

        assertEquals(listOf("bg", "a"), at1.strokes.map { it.id })
        assertEquals(100, at1.canvasWidth)
        assertEquals(200, at1.canvasHeight)
    }

    @Test
    fun expandedFramesRepiteCadaTrazoSegunSuDuracion() {
        val drawing = Drawing(
            strokes = (1..16).map { stroke("s$it", StrokeTool.Brush.key, it.toLong()) }
        )
        val model = buildTimeLapseModel(drawing, TimeLapseConfig())
        val frames = model.expandedFrames()

        // 16 trazos × 12 frames + 45 de pausa final.
        assertEquals(16 * 12 + 45, frames.size)
        assertEquals(model.totalFrames, frames.size)

        // Cada trazo, repetido 12 veces en orden (1..16).
        frames.take(16 * 12).forEachIndexed { index, strokeCount ->
            assertEquals(index / 12 + 1, strokeCount)
        }
        // La pausa final muestra el dibujo completo (16) durante 45 frames.
        assertEquals(List(45) { 16 }, frames.takeLast(45))
    }
}
