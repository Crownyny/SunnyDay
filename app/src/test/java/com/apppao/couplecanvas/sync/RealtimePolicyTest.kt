package com.apppao.couplecanvas.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresión del bug de tráfico Realtime que agotó la cuota de egress:
 * - reconexión en bucle a intervalo fijo (ahora backoff acotado), y
 * - reenvío del encuadre cada 2 s aunque no cambiara (ahora solo on-change).
 */
class RealtimePolicyTest {

    @Test
    fun `backoff crece exponencialmente`() {
        assertEquals(3_000L, RealtimePolicy.reconnectDelayMs(0))
        assertEquals(6_000L, RealtimePolicy.reconnectDelayMs(1))
        assertEquals(12_000L, RealtimePolicy.reconnectDelayMs(2))
        assertEquals(24_000L, RealtimePolicy.reconnectDelayMs(3))
        assertEquals(48_000L, RealtimePolicy.reconnectDelayMs(4))
    }

    @Test
    fun `backoff nunca supera el tope ni desborda`() {
        assertEquals(60_000L, RealtimePolicy.reconnectDelayMs(5))
        assertEquals(60_000L, RealtimePolicy.reconnectDelayMs(6))
        assertEquals(60_000L, RealtimePolicy.reconnectDelayMs(100))
        assertEquals(60_000L, RealtimePolicy.reconnectDelayMs(Int.MAX_VALUE))
    }

    @Test
    fun `solo se anuncia conectado en la transicion`() {
        // Cada heartbeat (60 s) produce un reply ok; no debe re-anunciar
        // «conectado» ni re-disparar la carga de mensajes/perfil.
        assertTrue(
            RealtimePolicy.shouldNotifyConnected(wasConnected = false, replyStatus = "ok")
        )
        assertFalse(
            RealtimePolicy.shouldNotifyConnected(wasConnected = true, replyStatus = "ok")
        )
        assertFalse(
            RealtimePolicy.shouldNotifyConnected(wasConnected = false, replyStatus = "error")
        )
        assertFalse(
            RealtimePolicy.shouldNotifyConnected(wasConnected = false, replyStatus = null)
        )
    }

    @Test
    fun `el encuadre sin cambios no se envia`() {
        // Clave del bug: aunque pase mucho tiempo, si nada cambió no se envía.
        assertFalse(
            RealtimePolicy.shouldSendViewport(
                changed = false,
                nowMs = 10_000L,
                lastSentAtMs = 0L
            )
        )
    }

    @Test
    fun `el encuadre cambiado respeta el intervalo minimo`() {
        assertFalse(
            RealtimePolicy.shouldSendViewport(
                changed = true,
                nowMs = 100L,
                lastSentAtMs = 0L,
                minIntervalMs = 200L
            )
        )
        assertTrue(
            RealtimePolicy.shouldSendViewport(
                changed = true,
                nowMs = 200L,
                lastSentAtMs = 0L,
                minIntervalMs = 200L
            )
        )
    }

    @Test
    fun `el encuadre cambiado tras el intervalo se envia`() {
        assertTrue(
            RealtimePolicy.shouldSendViewport(
                changed = true,
                nowMs = 5_000L,
                lastSentAtMs = 0L
            )
        )
    }
}
