package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresión de la carga inicial del dibujo de la pareja: un fallo de red al
 * abrir la app no puede dejar el lienzo vacío para siempre.
 */
class HistoryLoaderTest {

    @Test
    fun `reintenta la carga del historial si falla`() {
        var attempts = 0
        val delays = mutableListOf<Long>()
        val results = mutableListOf<Result<List<Stroke>>>()
        val loader = HistoryLoader(
            scope = CoroutineScope(Dispatchers.Unconfined),
            fetch = {
                attempts++
                if (attempts == 1) error("sin red")
                listOf(Stroke(id = "remoto"))
            },
            onResult = { results += it },
            retryDelayMs = { delays += it }
        )

        loader.load()

        assertEquals(2, attempts)
        assertEquals(listOf(5_000L), delays)
        assertTrue(results[0].isFailure)
        assertEquals(listOf("remoto"), results.last().getOrThrow().map { it.id })
    }

    @Test
    fun `una carga correcta no reintenta`() {
        var attempts = 0
        val loader = HistoryLoader(
            scope = CoroutineScope(Dispatchers.Unconfined),
            fetch = {
                attempts++
                emptyList()
            },
            onResult = {},
            retryDelayMs = { error("no debe esperar") }
        )

        loader.load()

        assertEquals(1, attempts)
    }

    @Test
    fun `la espera crece y se limita al maximo`() {
        var attempts = 0
        val delays = mutableListOf<Long>()
        val loader = HistoryLoader(
            scope = CoroutineScope(Dispatchers.Unconfined),
            fetch = {
                attempts++
                if (attempts < 6) error("sin red")
                emptyList()
            },
            onResult = {},
            retryDelayMs = { delays += it },
            initialDelayMs = 1_000L,
            maxDelayMs = 4_000L
        )

        loader.load()

        assertEquals(listOf(1_000L, 2_000L, 4_000L, 4_000L, 4_000L), delays)
    }
}
