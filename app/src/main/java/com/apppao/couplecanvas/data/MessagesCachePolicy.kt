package com.apppao.couplecanvas.data

/**
 * Política de recarga de los mensajes del título.
 *
 * Bug que previene: `loadMessages()` se llamaba al conectar, al reanudar la app
 * y al abrir la pantalla, sin caché. En una sesión con varias reanudaciones
 * eran peticiones `pao_get_messages` repetidas en segundos (cuota y logs).
 */
object MessagesCachePolicy {

    /** Intervalo mínimo entre recargas automáticas. */
    const val MIN_INTERVAL_MS = 30_000L

    /** `force` siempre recarga; si no, solo tras [MIN_INTERVAL_MS]. */
    fun shouldLoad(nowMs: Long, lastLoadedAtMs: Long, force: Boolean): Boolean =
        force || nowMs - lastLoadedAtMs >= MIN_INTERVAL_MS
}
