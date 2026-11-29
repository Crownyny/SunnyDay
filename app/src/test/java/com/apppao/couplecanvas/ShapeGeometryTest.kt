package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.ShapeType
import com.apppao.couplecanvas.model.outline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapeGeometryTest {

    @Test
    fun vertexCountsAreCorrect() {
        val a = DrawPoint(0f, 0f)
        val b = DrawPoint(100f, 100f)

        assertEquals(2, ShapeType.Line.outline(a, b, 0).size)
        assertEquals(4, ShapeType.Rect.outline(a, b, 0).size)
        assertEquals(4, ShapeType.Rhombus.outline(a, b, 0).size)
        assertEquals(3, ShapeType.Triangle.outline(a, b, 0).size)
        assertEquals(48, ShapeType.Ellipse.outline(a, b, 0).size)
        assertEquals(64, ShapeType.Heart.outline(a, b, 0).size)
        assertEquals(6, ShapeType.Polygon.outline(a, b, 6).size)
        assertEquals(10, ShapeType.Star.outline(a, b, 5).size)
        assertTrue(ShapeType.Crescent.outline(a, b, 0).size > 20)
    }

    @Test
    fun segmentsAreClamped() {
        val a = DrawPoint(0f, 0f)
        val b = DrawPoint(100f, 100f)

        // Se limita al rango 3..12.
        assertEquals(3, ShapeType.Polygon.outline(a, b, 1).size)
        assertEquals(12, ShapeType.Polygon.outline(a, b, 99).size)
    }

    @Test
    fun fromKeyMapsKnownKeys() {
        assertEquals(ShapeType.Star, ShapeType.fromKey("star"))
        assertEquals(ShapeType.Triangle, ShapeType.fromKey("triangle"))
        assertEquals(null, ShapeType.fromKey("unknown"))
    }
}
