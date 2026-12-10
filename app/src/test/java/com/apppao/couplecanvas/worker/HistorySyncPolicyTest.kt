package com.apppao.couplecanvas.worker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de `HistorySyncPolicy`: la nube del historial se consulta 1 vez/día. */
class HistorySyncPolicyTest {

    @Test
    fun `consulta la nube si no se sincronizo hoy`() {
        assertTrue(HistorySyncPolicy.shouldSyncToday(lastSyncedDay = null, today = "2026-12-08"))
        assertTrue(HistorySyncPolicy.shouldSyncToday("2026-12-07", "2026-12-08"))
    }

    @Test
    fun `no repite la consulta el mismo dia`() {
        assertFalse(HistorySyncPolicy.shouldSyncToday("2026-12-08", "2026-12-08"))
    }
}
