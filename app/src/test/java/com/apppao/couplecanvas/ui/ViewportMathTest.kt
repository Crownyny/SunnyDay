package com.apppao.couplecanvas.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun `el tablero 3 4 se ajusta al ancho cuando sobra altura`() {
        assertEquals(900f, boardWidthIn(900f, 2000f), 0.001f)
    }

    @Test
    fun `el tablero 3 4 se ajusta a la altura cuando sobra anchura`() {
        assertEquals(375f, boardWidthIn(1000f, 500f), 0.001f)
    }

    @Test
    fun `el tablero conserva la proporcion y no se sale del area`() {
        val width = boardWidthIn(1080f, 2340f)

        assertEquals(1080f, width, 0.001f)
        // 1080 x 1440 (3:4) cabe de sobra en 2340 de alto.
        assertEquals(1440f, width / (3f / 4f), 0.001f)
    }

    @Test
    fun `un area invalida no genera tablero`() {
        assertEquals(0f, boardWidthIn(0f, 100f), 0.001f)
        assertEquals(0f, boardWidthIn(100f, -5f), 0.001f)
        assertEquals(0f, boardWidthIn(100f, 100f, 0f), 0.001f)
    }

    @Test
    fun `la vista centrada en la pagina no se mueve`() {
        val offset = clampViewToSafeArea(
            viewOffset = Offset.Zero,
            viewScale = 1f,
            fitOffset = Offset.Zero,
            fitScale = 1f,
            boardWidth = 1000f,
            boardHeight = 1000f,
            safe = Rect(-1500f, -1500f, 2500f, 2500f)
        )

        assertEquals(Offset.Zero, offset)
    }

    @Test
    fun `un paneo lejano se acota al area segura`() {
        val safe = Rect(-1500f, -1500f, 2500f, 2500f)

        val positive = clampViewToSafeArea(
            Offset(10_000f, 10_000f), 1f, Offset.Zero, 1f, 1000f, 1000f, safe
        )
        val negative = clampViewToSafeArea(
            Offset(-10_000f, -10_000f), 1f, Offset.Zero, 1f, 1000f, 1000f, safe
        )

        assertEquals(1500f, positive.x, 0.01f)
        assertEquals(1500f, positive.y, 0.01f)
        assertEquals(-1500f, negative.x, 0.01f)
        assertEquals(-1500f, negative.y, 0.01f)
    }

    @Test
    fun `la vista acotada nunca muestra fuente fuera del area segura`() {
        val safe = Rect(-1500f, -1500f, 2500f, 2500f)
        val clamped = clampViewToSafeArea(
            Offset(10_000f, -10_000f), 1f, Offset.Zero, 1f, 1000f, 1000f, safe
        )

        val sourceMinX = (0f - clamped.x) / 1f
        val sourceMaxX = (1000f - clamped.x) / 1f
        val sourceMinY = (0f - clamped.y) / 1f
        val sourceMaxY = (1000f - clamped.y) / 1f

        assertTrue(sourceMinX >= safe.left - 0.01f)
        assertTrue(sourceMaxX <= safe.right + 0.01f)
        assertTrue(sourceMinY >= safe.top - 0.01f)
        assertTrue(sourceMaxY <= safe.bottom + 0.01f)
    }

    @Test
    fun `con el zoom minimo la vista se centra en el area segura`() {
        val clamped = clampViewToSafeArea(
            Offset(9_999f, -9_999f),
            0.25f,
            Offset.Zero,
            1f,
            1000f,
            1000f,
            Rect(-1500f, -1500f, 2500f, 2500f)
        )

        assertEquals(375f, clamped.x, 0.01f)
        assertEquals(375f, clamped.y, 0.01f)
    }

    @Test
    fun `una transformacion invalida no cambia la vista`() {
        val offset = Offset(123f, 456f)

        assertEquals(
            offset,
            clampViewToSafeArea(offset, 0f, Offset.Zero, 1f, 1000f, 1000f, Rect(-1f, -1f, 1f, 1f))
        )
        assertEquals(
            offset,
            clampViewToSafeArea(offset, 1f, Offset.Zero, 1f, 0f, 1000f, Rect(-1f, -1f, 1f, 1f))
        )
    }
}
