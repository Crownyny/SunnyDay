package com.apppao.couplecanvas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de la geometría del modo «dibujo completo»: el dibujo entero encaja
 * (contain) sobre un fondo que llena la pantalla (cover).
 */
class WallpaperFitTest {

    @Test
    fun `calcula cover y contain para una pantalla vertical`() {
        val (cover, contain) = fitAllRects(
            imageWidth = 300,
            imageHeight = 400,
            outputWidth = 1080,
            outputHeight = 2340
        )

        assertEquals(-337.5f, cover.left, 0.01f)
        assertEquals(0f, cover.top, 0.01f)
        assertEquals(1417.5f, cover.right, 0.01f)
        assertEquals(2340f, cover.bottom, 0.01f)

        assertEquals(0f, contain.left, 0.01f)
        assertEquals(450f, contain.top, 0.01f)
        assertEquals(1080f, contain.right, 0.01f)
        assertEquals(1890f, contain.bottom, 0.01f)
    }

    @Test
    fun `calcula cover y contain para una salida apaisada`() {
        val (cover, contain) = fitAllRects(
            imageWidth = 300,
            imageHeight = 400,
            outputWidth = 2400,
            outputHeight = 1080
        )

        assertEquals(0f, cover.left, 0.01f)
        assertEquals(-1060f, cover.top, 0.01f)
        assertEquals(2400f, cover.right, 0.01f)
        assertEquals(2140f, cover.bottom, 0.01f)

        assertEquals(795f, contain.left, 0.01f)
        assertEquals(0f, contain.top, 0.01f)
        assertEquals(1605f, contain.right, 0.01f)
        assertEquals(1080f, contain.bottom, 0.01f)
    }

    @Test
    fun `el contain conserva la proporcion de la imagen`() {
        val (_, contain) = fitAllRects(300, 400, 1080, 2340)

        assertEquals(300f / 400f, contain.width / contain.height, 0.001f)
    }

    @Test
    fun `dimensiones invalidas no producen NaN`() {
        val (cover, contain) = fitAllRects(0, 0, 0, 0)

        assertTrue(cover.left.isFinite())
        assertTrue(cover.right.isFinite())
        assertTrue(contain.left.isFinite())
        assertTrue(contain.right.isFinite())
        assertTrue(contain.width > 0f)
        assertTrue(contain.height > 0f)
    }
}
