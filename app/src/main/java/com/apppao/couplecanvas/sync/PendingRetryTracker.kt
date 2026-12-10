package com.apppao.couplecanvas.sync

/**
 * Controla qué trazos tienen ya una cadena de reintento activa.
 *
 * Bug que previene: `retryPendingStrokes()` se ejecutaba en cada evento
 * «conectado» (antes, incluso en cada heartbeat). Cada pasada lanzaba un nuevo
 * `retryPending` por trazo pendiente, así que un trazo con la subida fallando
 * acumulaba una cadena nueva por minuto: RPC fallidos y logs de error
 * duplicados sin límite.
 *
 * No es thread-safe por diseño: se usa desde el hilo principal del ViewModel.
 */
class PendingRetryTracker {

    private val inFlight = mutableSetOf<String>()

    /** Marca el id como en reintento; `false` si ya había una cadena activa. */
    fun tryStart(id: String): Boolean = inFlight.add(id)

    /** Libera el id cuando su cadena termina (éxito, abandono o siguiente vuelta). */
    fun finish(id: String) {
        inFlight.remove(id)
    }

    fun isTracking(id: String): Boolean = id in inFlight

    val trackedIds: Set<String> get() = inFlight
}
