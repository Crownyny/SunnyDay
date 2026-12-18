package com.apppao.couplecanvas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cubre el bote de pintura: relleno conectado, respeto de contornos y el
 * fondo exterior que continúa fuera del bitmap del render.
 */
class FloodFillTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFFF0000.toInt()

    private fun grid(width: Int, height: Int, fill: Int = white): IntArray =
        IntArray(width * height) { fill }

    private fun IntArray.at(x: Int, y: Int, width: Int): Int = this[y * width + x]

    @Test
    fun `rellenar el fondo respeta un contorno cerrado`() {
        val width = 7
        val height = 7
        val pixels = grid(width, height)
        // Anillo de 3x3 alrededor del centro.
        for (i in 2..4) {
            pixels[2 * width + i] = black
            pixels[4 * width + i] = black
            pixels[i * width + 2] = black
            pixels[i * width + 4] = black
        }

        val touchesBorder = PixelFloodFill.fill(
            pixels, width, height, startX = 0, startY = 0, color = red, tolerance = 0
        )

        assertTrue(touchesBorder)
        assertEquals(red, pixels.at(0, 0, width))
        assertEquals(white, pixels.at(3, 3, width))
        assertEquals(black, pixels.at(2, 3, width))
    }

    @Test
    fun `rellenar dentro de un contorno no toca el fondo exterior`() {
        val width = 7
        val height = 7
        val pixels = grid(width, height)
        for (i in 2..4) {
            pixels[2 * width + i] = black
            pixels[4 * width + i] = black
            pixels[i * width + 2] = black
            pixels[i * width + 4] = black
        }

        val touchesBorder = PixelFloodFill.fill(
            pixels, width, height, startX = 3, startY = 3, color = red, tolerance = 0
        )

        assertFalse(touchesBorder)
        assertEquals(red, pixels.at(3, 3, width))
        assertEquals(white, pixels.at(0, 0, width))
    }

    @Test
    fun `un punto redondeado justo fuera del borde se pega al borde y rellena`() {
        // Regresión: el mapa fuente→bitmap podía dar x == width o y == height
        // por redondeo y el bote no hacía nada al tocar el fondo.
        val width = 4
        val height = 4
        val pixels = grid(width, height)

        val touchesBorder = PixelFloodFill.fill(
            pixels, width, height, startX = width, startY = height, color = red, tolerance = 0
        )

        assertTrue(touchesBorder)
        assertEquals(red, pixels.at(width - 1, height - 1, width))
        assertEquals(red, pixels.at(0, 0, width))
    }

    @Test
    fun `el fondo exterior cambia solo si el relleno toca el borde`() {
        assertEquals(white, PixelFloodFill.outerBackgroundAfter(white, red, false))
        assertEquals(red, PixelFloodFill.outerBackgroundAfter(white, red, true))
    }

    @Test
    fun `el relleno con opacidad mezcla con el color de destino`() {
        val halfRed = 0x80FF0000.toInt()

        val result = PixelFloodFill.blend(halfRed, white)

        assertEquals(0xFF, (result ushr 24) and 0xFF)
        assertEquals(255, (result ushr 16) and 0xFF)
        assertEquals(127, (result ushr 8) and 0xFF)
        assertEquals(127, result and 0xFF)
    }
}
