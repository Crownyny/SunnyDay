package com.apppao.couplecanvas.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de `MessagesCachePolicy`: no recargar mensajes en ráfaga. */
class MessagesCachePolicyTest {

    @Test
    fun `no recarga dentro del intervalo minimo`() {
        assertFalse(MessagesCachePolicy.shouldLoad(nowMs = 29_999L, lastLoadedAtMs = 0L, force = false))
    }

    @Test
    fun `recarga al alcanzar el intervalo`() {
        assertTrue(MessagesCachePolicy.shouldLoad(nowMs = 30_000L, lastLoadedAtMs = 0L, force = false))
    }

    @Test
    fun `force recarga siempre`() {
        assertTrue(MessagesCachePolicy.shouldLoad(nowMs = 1L, lastLoadedAtMs = 0L, force = true))
    }

    @Test
    fun `tras un fallo (marca a cero) se reintenta de inmediato`() {
        assertTrue(
            MessagesCachePolicy.shouldLoad(
                nowMs = 1_700_000_000_000L,
                lastLoadedAtMs = 0L,
                force = false
            )
        )
    }
}
