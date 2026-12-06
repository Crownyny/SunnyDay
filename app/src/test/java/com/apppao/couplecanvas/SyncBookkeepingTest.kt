package com.apppao.couplecanvas

import com.apppao.couplecanvas.sync.PrefsStore
import com.apppao.couplecanvas.sync.SyncBookkeeping
import org.junit.Assert.assertEquals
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
}
