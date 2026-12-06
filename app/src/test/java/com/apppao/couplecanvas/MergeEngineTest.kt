package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.sync.MergeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de la lógica pura de convergencia (`MergeEngine`), extraída de
 * `PaoViewModel`. Cubren el orden por secuencia de servidor (B1), el borrado
 * por id y el wipe ante sala vacía.
 */
class MergeEngineTest {

    private fun stroke(
        id: String,
        createdAt: Long,
        tool: String = "brush",
        dayKey: String? = null,
        seq: Long = 0L
    ) = Stroke(
        id = id,
        sender = "device-a",
        createdAt = createdAt,
        tool = tool,
        dayKey = dayKey,
        seq = seq
    )

    private fun ids(strokes: List<Stroke>) = strokes.map { it.id }

    // ── mergeRemoteUndo ───────────────────────────────────────────────────────

    @Test
    fun `mergeRemoteUndo elimina el trazo por id`() {
        val local = listOf(stroke("a", 1L), stroke("b", 2L))
        val result = MergeEngine.mergeRemoteUndo(local, "a")
        assertEquals(listOf("b"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteUndo no hace nada si el id no existe`() {
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeRemoteUndo(local, "zzz")
        assertEquals(ids(local), ids(result.strokes))
    }

    // ── mergeRemoteClear ──────────────────────────────────────────────────────

    @Test
    fun `mergeRemoteClear conserva pendientes y limpia el resto`() {
        val local = listOf(stroke("pending", 1L), stroke("confirmed", 2L))
        val result = MergeEngine.mergeRemoteClear(local, setOf("pending"), null)

        assertEquals(listOf("pending"), ids(result.strokes))
        assertEquals(listOf("pending"), ids(result.toSend))
    }

    @Test
    fun `mergeRemoteClear vacia el lienzo si no hay pendientes`() {
        val local = listOf(stroke("confirmed", 1L))
        val result = MergeEngine.mergeRemoteClear(local, emptySet(), null)

        assertTrue(result.strokes.isEmpty())
        assertEquals(emptySet<String>(), result.pendingIds)
    }

    // ── mergeRemoteStroke ─────────────────────────────────────────────────────

    @Test
    fun `mergeRemoteStroke ignora un id ya presente`() {
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeRemoteStroke(local, stroke("a", 99L), 0L)
        assertEquals(ids(local), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke ordena por createdAt`() {
        val local = listOf(stroke("a", 10L))
        val result = MergeEngine.mergeRemoteStroke(local, stroke("b", 5L), 0L)
        assertEquals(listOf("b", "a"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke con marcador de dia nuevo archiva y conserva lo reciente`() {
        val todayStart = 1_000_000L
        val oldMarker = stroke("m-old", todayStart - 1, tool = "day_marker", dayKey = "2026-12-04")
        val old = stroke("old", todayStart - 1)
        val recent = stroke("recent", todayStart + 100)
        val local = listOf(oldMarker, old, recent)
        val newMarker = stroke("m-new", todayStart, tool = "day_marker", dayKey = "2026-12-05")

        val result = MergeEngine.mergeRemoteStroke(local, newMarker, todayStart)

        assertEquals(listOf("m-new", "recent"), ids(result.strokes))
        assertEquals(listOf("recent"), ids(result.toSend))
        assertEquals(listOf("old"), result.toUndo)
        assertEquals(setOf("recent"), result.pendingIds)
        // El día anterior se archiva con su marcador y los trazos viejos.
        assertEquals(listOf("m-old", "old"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `mergeRemoteStroke con marcador de dia anterior se ignora`() {
        val todayStart = 1_000_000L
        val current = stroke("m", todayStart, tool = "day_marker", dayKey = "2026-12-05")
        val older = stroke("m-old", todayStart, tool = "day_marker", dayKey = "2026-12-04")

        val result = MergeEngine.mergeRemoteStroke(listOf(current), older, todayStart)

        assertEquals(listOf("m"), ids(result.strokes))
    }

    // ── mergeHistory ──────────────────────────────────────────────────────────

    @Test
    fun `mergeHistory primera vez comparte todo lo local`() {
        val local = listOf(stroke("a", 1L), stroke("b", 2L))
        val result = MergeEngine.mergeHistory(local, emptyList(), emptySet(), null, false, 100_000L)

        assertEquals(ids(local), ids(result.strokes))
        assertEquals(ids(local), ids(result.toSend))
        assertEquals(true, result.initialized)
    }

    @Test
    fun `mergeHistory sala vacia e inicializada sin pendientes limpia el lienzo`() {
        // Con lápidas duraderas (Tier B), "vacío" en el servidor significa una
        // limpieza real, así que el cliente debe reflejarla.
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeHistory(local, emptyList(), emptySet(), null, true, 100_000L)

        assertTrue(result.strokes.isEmpty())
    }

    @Test
    fun `mergeHistory sala vacia con pendientes conserva lo pendiente`() {
        val local = listOf(stroke("pending", 1L), stroke("confirmed", 2L))
        val result = MergeEngine.mergeHistory(local, emptyList(), setOf("pending"), null, true, 100_000L)

        assertEquals(listOf("pending"), ids(result.strokes))
        assertEquals(listOf("pending"), ids(result.toSend))
    }

    @Test
    fun `mergeHistory conserva solo pendientes propios y descarta el resto`() {
        val now = 100_000L
        // "recent" y "old" no están en pendingIds: se descartan (antes "recent"
        // se conservaba por el corte de 10 s, lo que resucitaba trazos deshechos).
        val local = listOf(
            stroke("pending", now + 5),
            stroke("recent", now - 1),
            stroke("old", now - 60_000)
        )
        val remote = listOf(stroke("r1", now - 100), stroke("r2", now - 50))

        val result = MergeEngine.mergeHistory(local, remote, setOf("pending"), null, true, now)

        assertEquals(listOf("r1", "r2", "pending"), ids(result.strokes))
        assertEquals(listOf("pending"), ids(result.toSend))
    }

    @Test
    fun `mergeHistory no re-anade un trazo en deletedIds`() {
        // El fetch devuelve un trazo que este teléfono deshizo/limpió: se ignora.
        val remote = listOf(stroke("a", 1L), stroke("b", 2L))
        val result = MergeEngine.mergeHistory(
            emptyList(), remote, emptySet(), null, true, 0L, deletedIds = setOf("a")
        )
        assertEquals(listOf("b"), ids(result.strokes))
    }

    @Test
    fun `mergeHistory descarta un pendiente que ya esta en remoto`() {
        val now = 100_000L
        val local = listOf(stroke("x", now - 50))
        val remote = listOf(stroke("x", now - 50))

        val result = MergeEngine.mergeHistory(local, remote, setOf("x"), null, true, now)

        // "x" ya está en remoto, así que no se duplica.
        assertEquals(listOf("x"), ids(result.strokes))
        assertTrue(result.toSend.isEmpty())
    }

    // ── Orden por secuencia del servidor (B1) ────────────────────────────────

    @Test
    fun `mergeHistory ordena por seq del servidor y no por createdAt`() {
        // createdAt desordenado (relojes desincronizados) pero seq correcto:
        // el orden debe seguir a la secuencia del servidor.
        val remote = listOf(
            stroke("s1", createdAt = 100L, seq = 1L),
            stroke("s2", createdAt = 50L, seq = 2L)
        )
        val result = MergeEngine.mergeHistory(emptyList(), remote, emptySet(), null, true, 0L)

        assertEquals(listOf("s1", "s2"), ids(result.strokes))
    }

    @Test
    fun `mergeHistory coloca los pendientes sin seq al final`() {
        val now = 1_000L
        val local = listOf(stroke("pending", createdAt = 1L, seq = 0L))
        val remote = listOf(stroke("confirmed", createdAt = 999L, seq = 1L))

        val result = MergeEngine.mergeHistory(local, remote, setOf("pending"), null, true, now)

        // El pendiente (seq == 0) va al final, encima del confirmado.
        assertEquals(listOf("confirmed", "pending"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke con seq 0 va encima de los confirmados`() {
        val local = listOf(stroke("confirmed", createdAt = 999L, seq = 1L))
        val result = MergeEngine.mergeRemoteStroke(local, stroke("nueva", createdAt = 1L, seq = 0L), 0L)

        assertEquals(listOf("confirmed", "nueva"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke ignora un trazo en deletedIds`() {
        // El otro teléfono reenvía un trazo que aquí ya se deshizo/limpió.
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeRemoteStroke(
            local, stroke("b", 2L), 0L, deletedIds = setOf("b")
        )
        assertEquals(listOf("a"), ids(result.strokes))
    }
}
