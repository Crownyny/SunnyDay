package com.apppao.couplecanvas.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresión del reinicio de día entre teléfonos con husos distintos: el
 * teléfono atrasado no debe reiniciar hacia atrás ni archivar bajo un día
 * futuro, porque eso volvía a limpiar la sala y borraba trazos recién escritos.
 */
class DayBoundaryPolicyTest {

    @Test
    fun `solo se inicia un dia nuevo cuando la marca es anterior a hoy`() {
        assertTrue(
            DayBoundaryPolicy.shouldStartNewDay(
                markerDay = "2026-12-13",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.shouldStartNewDay(
                markerDay = "2026-12-14",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.shouldStartNewDay(
                markerDay = "2026-12-15",
                today = "2026-12-14"
            )
        )
        assertFalse(DayBoundaryPolicy.shouldStartNewDay(null, "2026-12-14"))
    }

    @Test
    fun `un marcador corrupto fuerza el avance para repararlo`() {
        assertTrue(
            DayBoundaryPolicy.shouldStartNewDay(
                markerDay = "???",
                today = "2026-12-14"
            )
        )
    }

    @Test
    fun `se detecta una marca de dia futura`() {
        assertTrue(
            DayBoundaryPolicy.isMarkerAhead(
                markerDay = "2026-12-15",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.isMarkerAhead(
                markerDay = "2026-12-14",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.isMarkerAhead(
                markerDay = "2026-12-13",
                today = "2026-12-14"
            )
        )
        assertFalse(DayBoundaryPolicy.isMarkerAhead(null, "2026-12-14"))
        assertFalse(DayBoundaryPolicy.isMarkerAhead("???", "2026-12-14"))
    }

    @Test
    fun `nunca se archiva el dia actual ni uno futuro`() {
        assertTrue(
            DayBoundaryPolicy.shouldArchivePastDay(
                markerDay = "2026-12-13",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.shouldArchivePastDay(
                markerDay = "2026-12-14",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.shouldArchivePastDay(
                markerDay = "2026-12-15",
                today = "2026-12-14"
            )
        )
        assertFalse(
            DayBoundaryPolicy.shouldArchivePastDay(
                markerDay = "???",
                today = "2026-12-14"
            )
        )
        assertFalse(DayBoundaryPolicy.shouldArchivePastDay(null, "2026-12-14"))
    }
}
