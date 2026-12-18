package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Descarga el estado remoto de la sala y reintenta con espera creciente si la
 * red falla.
 *
 * El fetch se hacía una sola vez al conectar: si fallaba al abrir la app (red
 * todavía no lista), el dibujo de la pareja no se cargaba y el lienzo se veía
 * vacío hasta reiniciar o reconectar.
 *
 * [onResult] se invoca en cada intento; `load()` cancela cualquier carga en
 * curso antes de empezar. Los reintentos solo terminan al tener éxito o al
 * cancelar el loader (cambio de sala o cierre del ViewModel).
 */
internal class HistoryLoader(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> List<Stroke>,
    private val onResult: (Result<List<Stroke>>) -> Unit,
    private val retryDelayMs: suspend (Long) -> Unit = { delay(it) },
    private val initialDelayMs: Long = 5_000L,
    private val maxDelayMs: Long = 60_000L
) {
    private var job: Job? = null

    fun load() {
        job?.cancel()
        job = scope.launch {
            var delayMs = initialDelayMs
            while (isActive) {
                val result = try {
                    Result.success(fetch())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Result.failure(error)
                }
                if (!isActive) return@launch
                onResult(result)
                if (result.isSuccess) return@launch
                retryDelayMs(delayMs)
                delayMs = (delayMs * 2).coerceAtMost(maxDelayMs)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
