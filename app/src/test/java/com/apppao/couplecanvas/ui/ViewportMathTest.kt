package com.apppao.couplecanvas.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests de la geometría para compartir el encuadre entre los dos teléfonos.
 */
class ViewportMathTest {

    @Test
    fun `convierte un rect visible a fracciones del lienzo`() {
        val r = viewportFractions(
            topLeftSource = Offset(100f, 200f),
            bottomRightSource = Offset(300f, 600f),
            sourceWidth = 1000f,
            sourceHeight = 800f
        )

        assertEquals(0.1f, r.left, 0.001f)
        assertEquals(0.25f, r.top, 0.001f)
        assertEquals(0.3f, r.right, 0.001f)
        assertEquals(0.75f, r.bottom, 0.001f)
    }

    @Test
    fun `con fuente invalida devuelve el lienzo completo`() {
        val r = viewportFractions(Offset.Zero, Offset.Zero, 0f, 0f)

        assertEquals(Rect(0f, 0f, 1f, 1f), r)
    }

    @Test
    fun `encuadra un rect fuente en el tablero`() {
        val t = focusOnSourceRect(
            sourceRect = Rect(100f, 100f, 300f, 300f),
            fitOffset = Offset.Zero,
            fitScale = 1f,
            boardSize = IntSize(1000, 1000)
        )

        // El rect de 200x200 se muestra a escala 5 y queda centrado.
        assertEquals(5f, t.scale, 0.001f)
        assertEquals(-500f, t.offset.x, 0.001f)
        assertEquals(-500f, t.offset.y, 0.001f)
    }

    @Test
    fun `el encuadre respeta la escala maxima`() {
        val t = focusOnSourceRect(
            sourceRect = Rect(0f, 0f, 10f, 10f),
            fitOffset = Offset.Zero,
            fitScale = 1f,
            boardSize = IntSize(1000, 1000)
        )

        assertEquals(5f, t.scale, 0.001f)
    }

    @Test
    fun `un rect invalido no cambia el encuadre`() {
        val t = focusOnSourceRect(
            sourceRect = Rect(10f, 10f, 10f, 10f),
            fitOffset = Offset.Zero,
            fitScale = 1f,
            boardSize = IntSize(1000, 1000)
        )

        assertEquals(1f, t.scale, 0.001f)
        assertEquals(Offset.Zero, t.offset)
    }
}
