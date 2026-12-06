package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.sync.MergeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de integración del flujo de sincronización: un servidor en memoria
 * que replica las RPC de `schema.sql` (lápidas + `seq`) contra el `MergeEngine`
 * del cliente. Fijan los escenarios que antes "resucitaban" trazos al deshacer
 * o limpiar.
 */
class SyncScenarioTest {

    private fun stroke(id: String, createdAt: Long = 0L, tool: String = "brush") =
        Stroke(id = id, sender = "me", createdAt = createdAt, tool = tool)

    /** Servidor en memoria con la semántica de `pao_strokes` (lápida + seq). */
    private class FakeServer {
        private class Row(var stroke: Stroke, var deleted: Boolean, val seq: Long)

        private val rows = LinkedHashMap<String, Row>()
        private var nextSeq = 1L

        fun add(stroke: Stroke): Long {
            val existing = rows[stroke.id]
            if (existing != null) {
                existing.stroke = stroke
                existing.deleted = false // el upsert quita la lápida
                return existing.seq
            }
            val seq = nextSeq++
            rows[stroke.id] = Row(stroke.copy(seq = seq), deleted = false, seq = seq)
            return seq
        }

        fun delete(id: String) {
            rows[id]?.deleted = true
        }

        fun clear() {
            rows.values.forEach { it.deleted = true }
        }

        fun live(): List<Stroke> =
            rows.values.filter { !it.deleted }.map { it.stroke }.sortedBy { it.seq }
    }

    private fun fetch(local: List<Stroke>, server: FakeServer, deleted: Set<String>): List<Stroke> =
        MergeEngine.mergeHistory(
            local = local,
            remote = server.live(),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            now = 0L,
            deletedIds = deleted
        ).strokes

    @Test
    fun `tras deshacer, un fetch no resucita el trazo`() {
        val server = FakeServer()
        val a = stroke("a", 1)
        val b = stroke("b", 2)
        val c = stroke("c", 3)
        listOf(a, b, c).forEach { server.add(it) }

        var local = listOf(a, b, c)
        val deleted = mutableSetOf<String>()

        // deshacer "c"
        local = local.filterNot { it.id == "c" }
        deleted += "c"
        server.delete("c")

        local = fetch(local, server, deleted)

        assertFalse(local.any { it.id == "c" })
        assertEquals(setOf("a", "b"), local.map { it.id }.toSet())
    }

    @Test
    fun `un fetch viejo (antes de la lapida) tampoco resucita lo deshecho`() {
        val server = FakeServer()
        val a = stroke("a", 1)
        val b = stroke("b", 2)
        listOf(a, b).forEach { server.add(it) }
        // Captura del servidor ANTES de deshacer (lectura vieja).
        val staleSnapshot = server.live()

        val deleted = mutableSetOf("b") // ya deshecho en este teléfono
        val local = listOf(a)

        val merged = MergeEngine.mergeHistory(
            local, staleSnapshot, emptySet(), null, true, 0L, deletedIds = deleted
        ).strokes

        assertFalse(merged.any { it.id == "b" })
    }

    @Test
    fun `limpiar y dibujar nuevos sobrevive a un fetch`() {
        val server = FakeServer()
        listOf(stroke("a", 1), stroke("b", 2), stroke("c", 3)).forEach { server.add(it) }

        val deleted = mutableSetOf("a", "b", "c")
        server.clear()
        val d = stroke("d", 4)
        val e = stroke("e", 5)
        server.add(d)
        server.add(e)

        val local = fetch(listOf(d, e), server, deleted)

        assertEquals(setOf("d", "e"), local.map { it.id }.toSet())
    }

    @Test
    fun `redo tras undo vuelve a mostrar el trazo`() {
        val server = FakeServer()
        val a = stroke("a", 1)
        server.add(a)
        val deleted = mutableSetOf<String>()

        // undo
        deleted += "a"
        server.delete("a")
        var local = fetch(emptyList(), server, deleted)
        assertTrue(local.isEmpty())

        // redo
        deleted -= "a"
        server.add(a)
        local = fetch(emptyList(), server, deleted)
        assertEquals(setOf("a"), local.map { it.id }.toSet())
    }
}
