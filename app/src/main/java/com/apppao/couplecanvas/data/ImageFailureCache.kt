package com.apppao.couplecanvas.data

/**
 * Caché negativa de descargas de imágenes (por URL).
 *
 * Bug que previene: `ensureImagesDownloaded()` se ejecuta en cada merge y
 * reintentaba una y otra vez las imágenes cuya URL falla (por ejemplo, una
 * imagen borrada de Storage), generando GETs y logs sin límite. Tras un fallo
 * la URL queda bloqueada durante [ttlMs]; un éxito la desbloquea.
 *
 * No es thread-safe: se usa desde el hilo principal del ViewModel.
 */
class ImageFailureCache(private val ttlMs: Long = DEFAULT_TTL_MS) {

    private val failedAt = mutableMapOf<String, Long>()

    fun isBlocked(url: String, nowMs: Long): Boolean {
        val at = failedAt[url] ?: return false
        if (nowMs - at >= ttlMs) {
            failedAt.remove(url)
            return false
        }
        return true
    }

    fun markFailed(url: String, nowMs: Long) {
        failedAt[url] = nowMs
    }

    fun markSuccess(url: String) {
        failedAt.remove(url)
    }

    companion object {
        /** 10 minutos: suficiente para no martillear y corto para reintentar. */
        const val DEFAULT_TTL_MS = 10L * 60L * 1000L
    }
}
