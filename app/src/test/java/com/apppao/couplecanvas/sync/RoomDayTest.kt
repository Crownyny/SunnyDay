package com.apppao.couplecanvas.sync

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/**
 * El día de la sala se corta a la medianoche de Colombia para los dos
 * teléfonos, sin importar su zona local.
 */
class RoomDayTest {

    @Test
    fun `la medianoche de colombia separa el dia viejo del nuevo`() {
        assertEquals(
            "2026-12-13",
            currentRoomDay(Instant.parse("2026-12-14T04:59:59Z"))
        )
        assertEquals(
            "2026-12-14",
            currentRoomDay(Instant.parse("2026-12-14T05:00:00Z"))
        )
    }

    @Test
    fun `el dia de sala empieza a las cinco UTC`() {
        assertEquals(
            Instant.parse("2026-12-14T05:00:00Z").toEpochMilli(),
            startOfRoomDay("2026-12-14")
        )
        // Colombia no cambia de horario: también en julio son las 05:00 UTC.
        assertEquals(
            Instant.parse("2026-07-15T05:00:00Z").toEpochMilli(),
            startOfRoomDay("2026-07-15")
        )
    }
}
