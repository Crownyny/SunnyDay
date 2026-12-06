package com.apppao.couplecanvas.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de la matemática de zoom/paneo del lienzo. Previenen regresiones en
 * `applyPanZoom`, usada por el gesto de dos dedos y por la herramienta Mover.
 */
class CanvasTransformTest {

    @Test
    fun `paneo puro mantiene la escala y desplaza el offset`() {
        val t = applyPanZoom(
            viewOffset = Offset(10f, 20f),
            viewScale = 1f,
            centroid = Offset(100f, 100f),
            pan = Offset(5f, -7f),
            zoom = 1f
        )

        assertEquals(1f, t.scale, 0.001f)
        assertEquals(15f, t.offset.x, 0.001f)
        assertEquals(13f, t.offset.y, 0.001f)
    }

    @Test
    fun `zoom alrededor del pivote no mueve el punto pivote`() {
        val t = applyPanZoom(
            viewOffset = Offset.Zero,
            viewScale = 1f,
            centroid = Offset(100f, 100f),
            pan = Offset.Zero,
            zoom = 2f
        )

        assertEquals(2f, t.scale, 0.001f)
        // El punto de contenido bajo (100,100) sigue en (100,100).
        assertEquals(-100f, t.offset.x, 0.001f)
        assertEquals(-100f, t.offset.y, 0.001f)
    }

    @Test
    fun `la escala se limita al maximo`() {
        val t = applyPanZoom(
            viewOffset = Offset.Zero,
            viewScale = 4f,
            centroid = Offset(50f, 50f),
            pan = Offset.Zero,
            zoom = 10f
        )

        assertEquals(5f, t.scale, 0.001f)
    }

    @Test
    fun `la escala se limita al minimo`() {
        val t = applyPanZoom(
            viewOffset = Offset.Zero,
            viewScale = 0.3f,
            centroid = Offset(50f, 50f),
            pan = Offset.Zero,
            zoom = 0.1f
        )

        assertEquals(0.25f, t.scale, 0.001f)
    }

    @Test
    fun `zoom relativo devuelve 1 sin span`() {
        assertEquals(1f, relativeZoom(0f, 0f), 0.001f)
        assertEquals(1f, relativeZoom(0f, 10f), 0.001f)
        assertEquals(1f, relativeZoom(10f, 0f), 0.001f)
    }

    @Test
    fun `zoom relativo se limita y calcula`() {
        assertEquals(2f, relativeZoom(10f, 100f), 0.001f)
        assertEquals(0.5f, relativeZoom(10f, 1f), 0.001f)
        assertEquals(1.5f, relativeZoom(20f, 30f), 0.001f)
    }

    @Test
    fun `no aplica zoom ni paneo al cambiar el numero de dedos`() {
        // Evita el salto de centroide al apoyar o levantar un dedo.
        assertFalse(shouldApplyPanZoom(1, 2))
        assertFalse(shouldApplyPanZoom(2, 1))
        assertFalse(shouldApplyPanZoom(0, 1))
        assertFalse(shouldApplyPanZoom(2, 3))
    }

    @Test
    fun `aplica zoom y paneo si el numero de dedos no cambia`() {
        assertTrue(shouldApplyPanZoom(1, 1))
        assertTrue(shouldApplyPanZoom(2, 2))
        assertTrue(shouldApplyPanZoom(3, 3))
    }

    @Test
    fun `escala el rect al nuevo tamano del lienzo`() {
        val scaled = scaleRectToCanvas(
            rect = Rect(100f, 150f, 200f, 300f),
            previous = IntSize(1000, 1000),
            current = IntSize(2000, 2000)
        )

        assertEquals(200f, scaled.left, 0.001f)
        assertEquals(300f, scaled.top, 0.001f)
        assertEquals(400f, scaled.right, 0.001f)
        assertEquals(600f, scaled.bottom, 0.001f)
    }

    @Test
    fun `el mismo tamano no cambia el rect`() {
        val rect = Rect(10f, 20f, 30f, 40f)
        val scaled = scaleRectToCanvas(rect, IntSize(800, 600), IntSize(800, 600))

        assertEquals(rect, scaled)
    }

    @Test
    fun `un tamano invalido no cambia el rect`() {
        val rect = Rect(10f, 20f, 30f, 40f)
        val scaled = scaleRectToCanvas(rect, IntSize(0, 0), IntSize(800, 600))

        assertEquals(rect, scaled)
    }
}
