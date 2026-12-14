package com.apppao.couplecanvas

import com.apppao.couplecanvas.sync.PrefsStore
import com.apppao.couplecanvas.sync.SyncBookkeeping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de `SyncBookkeeping` (puro, sin Android). */
class SyncBookkeepingTest {

    private class FakeStore : PrefsStore {
        val sets = mutableMapOf<String, Set<String>>()
        val strings = mutableMapOf<String, String>()
        override fun getStringSet(key: String): Set<String> = sets[key] ?: emptySet()
        override fun putStringSet(key: String, value: Set<String>) { sets[key] = value }
        override fun getString(key: String): String? = strings[key]
        override fun putString(key: String, value: String) { strings[key] = value }
        override fun remove(key: String) { strings.remove(key) }
    }

    @Test
    fun `pending persiste por sala`() {
        val store = FakeStore()
        val a = SyncBookkeeping(store)
        a.load("ROOM1")
        a.markPending("x")
        a.markPending("y")
        assertEquals(setOf("x", "y"), a.pendingIds)

        // Nueva instancia con la misma sala recarga lo persistido.
        val b = SyncBookkeeping(store)
        b.load("ROOM1")
        assertEquals(setOf("x", "y"), b.pendingIds)

        // Otra sala no ve los pendientes de ROOM1.
        val c = SyncBookkeeping(store)
        c.load("ROOM2")
        assertTrue(c.pendingIds.isEmpty())
    }

    @Test
    fun `clearPending y clearAllPending actualizan y persisten`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        s.markPending("a")
        s.markPending("b")
        s.clearPending("a")
        assertEquals(setOf("b"), s.pendingIds)
        s.clearAllPending()
        assertTrue(s.pendingIds.isEmpty())
        assertEquals(emptySet<String>(), store.getStringSet("pending_strokes_R"))
    }

    @Test
    fun `deleted persiste y se quita al rehacer`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        s.markDeleted(listOf("x", "y"))
        assertEquals(setOf("x", "y"), s.deletedIds)
        s.unmarkDeleted("x")
        assertEquals(setOf("y"), s.deletedIds)

        val t = SyncBookkeeping(store)
        t.load("R")
        assertEquals(setOf("y"), t.deletedIds)
        t.clearDeleted()
        assertTrue(t.deletedIds.isEmpty())
    }

    @Test
    fun `unmarkDeleted por lote solo quita las lapidas indicadas`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        s.markDeleted(listOf("ayer1", "ayer2", "hoy"))

        // Al archivar el día se descartan solo las lápidas de ese día; las de
        // hoy deben seguir para que un reenvío no resucite lo deshecho.
        s.unmarkDeleted(listOf("ayer1", "ayer2"))
        assertEquals(setOf("hoy"), s.deletedIds)

        val t = SyncBookkeeping(store)
        t.load("R")
        assertEquals(setOf("hoy"), t.deletedIds)
    }

    @Test
    fun `la generacion impide que un callback viejo limpie un redo`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")

        val primero = s.markPending("a")   // envío original
        s.clearPending("a")                // undo
        val segundo = s.markPending("a")   // redo

        // El callback del envío original llega tarde: no debe limpiar el redo.
        assertFalse(s.clearPendingIfCurrent("a", primero))
        assertTrue(s.isPending("a"))

        // El callback del redo sí limpia.
        assertTrue(s.clearPendingIfCurrent("a", segundo))
        assertFalse(s.isPending("a"))
    }

    @Test
    fun `un pendiente sin generacion se limpia con el token por defecto`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        // Añadido por el merge (replacePending), sin pasar por markPending.
        s.replacePending(setOf("a"))

        assertTrue(s.clearPendingIfCurrent("a", 0L))
        assertFalse(s.isPending("a"))
    }

    @Test
    fun `rotar lapidas conserva ayer y descarta anteayer`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")

        s.markDeleted(listOf("d1"))
        s.rotateDeletedIfNeeded("2001-01-02")
        assertEquals(setOf("d1"), s.deletedIds)

        s.markDeleted(listOf("d2"))
        s.rotateDeletedIfNeeded("2001-01-03")
        // d1 (anteayer) se descarta; d2 pasa a «ayer».
        assertEquals(setOf("d2"), s.deletedIds)
    }

    @Test
    fun `rotar dos veces el mismo dia no descarta nada`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")

        s.markDeleted(listOf("d1"))
        s.rotateDeletedIfNeeded("2001-01-02")
        s.rotateDeletedIfNeeded("2001-01-02")

        assertEquals(setOf("d1"), s.deletedIds)
    }

    @Test
    fun `la rotacion es global y no se repite al cambiar de sala`() {
        val store = FakeStore()
        val a = SyncBookkeeping(store)
        a.load("A")
        a.markDeleted(listOf("d1"))
        a.rotateDeletedIfNeeded("2001-01-02")

        // Cambiar de sala el mismo día no debe rotar otra vez (descartaría «ayer»).
        val b = SyncBookkeeping(store)
        b.load("B")
        b.rotateDeletedIfNeeded("2001-01-02")

        assertEquals(setOf("d1"), b.deletedIds)
    }

    @Test
    fun `un reloj hacia atras no rota las lapidas`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        s.markDeleted(listOf("d1"))
        s.rotateDeletedIfNeeded("2001-01-05")

        // El reloj vuelve al día anterior: no debe descartar lo de «ayer».
        s.rotateDeletedIfNeeded("2001-01-04")

        assertEquals(setOf("d1"), s.deletedIds)
    }

    @Test
    fun `marcador de reinicio diario por sala`() {
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        assertNull(s.pendingDayResetMarkerId())
        s.setPendingDayResetMarker("day-R-2026-12-06")
        assertEquals("day-R-2026-12-06", s.pendingDayResetMarkerId())
        s.clearPendingDayResetMarker()
        assertNull(s.pendingDayResetMarkerId())
    }

    @Test
    fun `un reinicio abandonado no queda como pendiente normal`() {
        // Regresión: si el marcador deja de ser el del día actual, no debe
        // quedarse en pendientes y acabar enviándose con `pao_add_stroke`
        // (saltaría el corte atómico y la validación del servidor).
        val store = FakeStore()
        val s = SyncBookkeeping(store)
        s.load("R")
        s.markPending("day-R-2026-12-06")
        s.setPendingDayResetMarker("day-R-2026-12-06")

        s.clearPending("day-R-2026-12-06")
        s.clearPendingDayResetMarker()

        assertFalse(s.isPending("day-R-2026-12-06"))
        assertNull(s.pendingDayResetMarkerId())
    }
}
