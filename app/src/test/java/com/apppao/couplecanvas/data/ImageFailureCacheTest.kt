package com.apppao.couplecanvas.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de `ImageFailureCache`: no reintentar URLs rotas sin límite. */
class ImageFailureCacheTest {

    private val url = "https://example.test/pao.png"

    @Test
    fun `una url nunca fallida no esta bloqueada`() {
        assertFalse(ImageFailureCache().isBlocked(url, nowMs = 0L))
    }

    @Test
    fun `tras un fallo queda bloqueada durante el ttl`() {
        val cache = ImageFailureCache(ttlMs = 10_000L)
        cache.markFailed(url, nowMs = 1_000L)

        assertTrue(cache.isBlocked(url, nowMs = 1_000L))
        assertTrue(cache.isBlocked(url, nowMs = 10_999L))
    }

    @Test
    fun `pasado el ttl se permite reintentar`() {
        val cache = ImageFailureCache(ttlMs = 10_000L)
        cache.markFailed(url, nowMs = 1_000L)

        assertFalse(cache.isBlocked(url, nowMs = 11_000L))
    }

    @Test
    fun `un exito desbloquea la url`() {
        val cache = ImageFailureCache(ttlMs = 10_000L)
        cache.markFailed(url, nowMs = 1_000L)
        cache.markSuccess(url)

        assertFalse(cache.isBlocked(url, nowMs = 1_001L))
    }
}
