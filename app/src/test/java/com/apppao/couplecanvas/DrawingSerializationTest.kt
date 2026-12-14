package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.BrushType
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawingSerializationTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun roundTripKeepsAllStrokeData() {
        val drawing = Drawing(
            strokes = listOf(
                Stroke(
                    points = listOf(DrawPoint(1f, 2f), DrawPoint(3.5f, 4.25f)),
                    colorArgb = 0xFFE85D8BL,
                    width = 8f
                ),
                Stroke(
                    points = listOf(DrawPoint(5f, 6f)),
                    colorArgb = 0xFF111111L,
                    width = 14f,
                    eraser = true
                ),
                Stroke(
                    points = listOf(DrawPoint(9f, 10f), DrawPoint(11f, 12f)),
                    colorArgb = 0xFF4C9AFFL,
                    width = 10f,
                    tool = "ellipse",
                    brush = "neon"
                ),
                Stroke(
                    points = listOf(DrawPoint(13f, 14f), DrawPoint(15f, 16f)),
                    colorArgb = 0xFFE53935L,
                    width = 6f,
                    tool = "shape",
                    shape = "star",
                    filled = true,
                    segments = 5,
                    rotation = 30f
                ),
                Stroke(
                    points = listOf(DrawPoint(20f, 20f), DrawPoint(30f, 30f)),
                    colorArgb = 0xFF000000L,
                    width = 0f,
                    tool = "emoji",
                    emoji = "😍",
                    rotation = 15f
                )
            )
        )

        val encoded = json.encodeToString(Drawing.serializer(), drawing)
        val decoded = json.decodeFromString(Drawing.serializer(), encoded)

        assertEquals(drawing, decoded)
    }

    @Test
    fun roundTripKeepsStrokeSourcePage() {
        val stroke = Stroke(
            points = listOf(DrawPoint(100f, 200f)),
            sourceWidth = 1028,
            sourceHeight = 1371
        )
        val drawing = Drawing(strokes = listOf(stroke))

        val encoded = json.encodeToString(Drawing.serializer(), drawing)
        val decoded = json.decodeFromString(Drawing.serializer(), encoded)

        assertEquals(1028, decoded.strokes.single().sourceWidth)
        assertEquals(1371, decoded.strokes.single().sourceHeight)
        assertEquals(drawing, decoded)
    }

    @Test
    fun aStrokeWithoutSourcePageDefaultsToZero() {
        val legacyJson = """
            {"strokes":[{"id":"a","points":[{"x":1.0,"y":2.0}]}],"canvasWidth":0,"canvasHeight":0}
        """.trimIndent()

        val decoded = json.decodeFromString(Drawing.serializer(), legacyJson)

        assertEquals(0, decoded.strokes.single().sourceWidth)
        assertEquals(0, decoded.strokes.single().sourceHeight)
    }

    @Test
    fun missingBrushFieldDefaultsToPen() {
        val legacyJson = """
            {"strokes":[{"id":"a","points":[{"x":1.0,"y":2.0}]}],"canvasWidth":0,"canvasHeight":0}
        """.trimIndent()

        val decoded = json.decodeFromString(Drawing.serializer(), legacyJson)

        assertEquals(BrushType.Pen.key, decoded.strokes.single().brush)
    }

    @Test
    fun missingFileContentFallsBackToEmptyDrawing() {
        val decoded = runCatching {
            json.decodeFromString(Drawing.serializer(), "")
        }.getOrDefault(Drawing())

        assertEquals(Drawing(), decoded)
    }
}
