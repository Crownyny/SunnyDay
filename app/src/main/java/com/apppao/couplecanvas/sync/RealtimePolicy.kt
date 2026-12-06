package com.apppao.couplecanvas.sync

/**
 * Política de tráfico del canal Realtime, extraída como funciones puras para
 * poder testearla sin Android.
 *
 * Bug que previene: la app reenviaba el encuadre cada 2 s aunque no cambiara y
 * reconectaba cada 3 s en bucle infinito. Con el keep-alive vivo eso generó
 * cientos de miles de mensajes al mes, ~12 GB de egress y un pico de 20
 * conexiones para solo dos teléfonos.
 */
internal object RealtimePolicy {

    /** Primer reintento de reconexión (ms). */
    const val BASE_RECONNECT_DELAY_MS = 3_000L

    /** Tope del backoff: 60 s, para no martillear el servidor para siempre. */
    const val MAX_RECONNECT_DELAY_MS = 60_000L

    /** Intervalo mínimo entre envíos de encuadre cuando SÍ cambió (ms). */
    const val VIEWPORT_MIN_INTERVAL_MS = 200L

    /**
     * Retraso de reconexión con backoff exponencial: 3, 6, 12, 24, 48 y 60 s
     * (tope). Nunca crece sin límite ni desborda.
     */
    fun reconnectDelayMs(attempt: Int): Long {
        val safeAttempt = attempt.coerceIn(0, 5)
        val delay = BASE_RECONNECT_DELAY_MS shl safeAttempt
        return delay.coerceAtMost(MAX_RECONNECT_DELAY_MS)
    }

    /**
     * Solo se envía el encuadre si de verdad cambió y ha pasado el intervalo
     * mínimo desde el último envío. Ya NO se reenvía por el simple paso del
     * tiempo: eso era el bucle de tráfico que reventó la cuota.
     */
    fun shouldSendViewport(
        changed: Boolean,
        nowMs: Long,
        lastSentAtMs: Long,
        minIntervalMs: Long = VIEWPORT_MIN_INTERVAL_MS
    ): Boolean {
        if (!changed) return false
        return nowMs - lastSentAtMs >= minIntervalMs
    }
}
