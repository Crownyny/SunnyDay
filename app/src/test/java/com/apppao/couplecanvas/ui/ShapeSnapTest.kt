package com.apppao.couplecanvas.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests de la lógica pura de imán (snap) de formas y emojis.
 *
 * Previenen regresiones en `computeCenterSnap`, que alinea el centro del objeto
 * con el centro del tablero y sus tercios mientras se arrastra.
 */
class ShapeSnapTest {

    @Test
    fun `alinea al centro horizontal cuando esta cerca`() {
        val snap = computeCenterSnap(
            x = 505f,
            y = 100f,
            boardWidth = 1000f,
            boardHeight = 1000f,
            threshold = 10f
        )

        assertEquals(-5f, snap.dx, 0.001f)
        assertEquals(500f, snap.guideX!!, 0.001f)
        assertNull(snap.guideY)
        assertEquals(0f, snap.dy, 0.001f)
    }

    @Test
    fun `alinea a los tercios cuando esta cerca`() {
        val snap = computeCenterSnap(
            x = 333f,
            y = 666f,
            boardWidth = 1000f,
            boardHeight = 1000f,
            threshold = 10f
        )

        assertEquals(1000f / 3f, snap.guideX!!, 0.001f)
        assertEquals(1000f * 2f / 3f, snap.guideY!!, 0.001f)
    }

    @Test
    fun `no alinea fuera del umbral`() {
        val snap = computeCenterSnap(
            x = 250f,
            y = 250f,
            boardWidth = 1000f,
            boardHeight = 1000f,
            threshold = 10f
        )

        assertNull(snap.guideX)
        assertNull(snap.guideY)
        assertEquals(0f, snap.dx, 0.001f)
        assertEquals(0f, snap.dy, 0.001f)
    }

    @Test
    fun `el umbral es inclusivo`() {
        // x = 490 está a 10 del centro (500), justo en el umbral.
        val snap = computeCenterSnap(
            x = 490f,
            y = 0f,
            boardWidth = 1000f,
            boardHeight = 1000f,
            threshold = 10f
        )

        assertEquals(500f, snap.guideX!!, 0.001f)
        assertEquals(10f, snap.dx, 0.001f)
    }

    @Test
    fun `tablero invalido no alinea nada`() {
        val snap = computeCenterSnap(
            x = 10f,
            y = 10f,
            boardWidth = 0f,
            boardHeight = 0f,
            threshold = 10f
        )

        assertNull(snap.guideX)
        assertNull(snap.guideY)
        assertEquals(0f, snap.dx, 0.001f)
        assertEquals(0f, snap.dy, 0.001f)
    }
}
