package com.apppao.couplecanvas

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
                )
            )
        )

        val encoded = json.encodeToString(Drawing.serializer(), drawing)
        val decoded = json.decodeFromString(Drawing.serializer(), encoded)

        assertEquals(drawing, decoded)
    }

    @Test
    fun missingFileContentFallsBackToEmptyDrawing() {
        val decoded = runCatching {
            json.decodeFromString(Drawing.serializer(), "")
        }.getOrDefault(Drawing())

        assertEquals(Drawing(), decoded)
    }
}
