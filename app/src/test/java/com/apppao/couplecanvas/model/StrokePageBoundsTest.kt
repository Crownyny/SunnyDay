package com.apppao.couplecanvas.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Regresión del bug por el que un trazo dibujado lejos de la página se perdía
 * al renderizar (el bitmap lo recortaba), así que parecía que «se borraba» al
 * levantar el dedo. Ahora se pega al borde del área dibujable y se conserva.
 */
class StrokePageBoundsTest {

    private fun stroke(vararg points: Pair<Float, Float>) = Stroke(
        points = points.map { DrawPoint(it.first, it.second) }
    )

    @Test
    fun `un trazo dentro de la pagina se conserva igual`() {
        val original = stroke(10f to 10f, 90f to 90f)

        assertEquals(original.points, original.clampedToDrawableArea(100, 100).points)
    }

    @Test
    fun `un trazo lejano se pega al borde dibujable en vez de perderse`() {
        // El caso real: tras paneo/zoom los puntos quedaban a miles de píxeles
        // y desaparecían al re-renderizar.
        val clamped = stroke(5000f to 5000f, 5100f to 5100f)
            .clampedToDrawableArea(1000, 1000)

        val edge = (1f + DRAWABLE_MARGIN_PAGES) * 1000f
        assertEquals(
            listOf(DrawPoint(edge, edge), DrawPoint(edge, edge)),
            clamped.points
        )
    }

    @Test
    fun `el area dibujable es la pagina mas el margen por los dos lados`() {
        val page = 1000
        val left = -DRAWABLE_MARGIN_PAGES * page
        val right = (1f + DRAWABLE_MARGIN_PAGES) * page

        val low = stroke(left - 500f to left - 500f).clampedToDrawableArea(page, page)
        val high = stroke(right + 500f to right + 500f).clampedToDrawableArea(page, page)

        assertEquals(listOf(DrawPoint(left, left)), low.points)
        assertEquals(listOf(DrawPoint(right, right)), high.points)
    }

    @Test
    fun `el area dibujable cubre el zoom minimo de 0_25x`() {
        // A 0,25x el tablero visible mide 4 páginas; el área dibujable también,
        // así ninguna zona visible queda fuera del render.
        val pagesVisibleAtMinZoom = 1f / 0.25f
        val drawablePages = 1f + 2f * DRAWABLE_MARGIN_PAGES

        assertEquals(pagesVisibleAtMinZoom, drawablePages, 0.0001f)
    }

    @Test
    fun `una pagina sin tamano conserva el trazo`() {
        val original = stroke(5000f to 5000f)

        assertSame(original, original.clampedToDrawableArea(0, 0))
    }
}
