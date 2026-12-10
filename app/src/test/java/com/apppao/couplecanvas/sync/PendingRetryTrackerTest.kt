package com.apppao.couplecanvas.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests de `PendingRetryTracker`: una sola cadena de reintento por trazo. */
class PendingRetryTrackerTest {

    @Test
    fun `no abre una segunda cadena para el mismo id`() {
        val tracker = PendingRetryTracker()

        assertTrue(tracker.tryStart("a"))
        // Un segundo «conectado» no debe abrir otra cadena para el mismo trazo.
        assertFalse(tracker.tryStart("a"))
        assertTrue(tracker.isTracking("a"))
    }

    @Test
    fun `finish libera el id para el siguiente intento`() {
        val tracker = PendingRetryTracker()
        tracker.tryStart("a")

        tracker.finish("a")

        assertFalse(tracker.isTracking("a"))
        assertTrue(tracker.tryStart("a"))
    }

    @Test
    fun `ids distintos se rastrean por separado`() {
        val tracker = PendingRetryTracker()

        assertTrue(tracker.tryStart("a"))
        assertTrue(tracker.tryStart("b"))
        tracker.finish("a")

        assertFalse(tracker.isTracking("a"))
        assertTrue(tracker.isTracking("b"))
        assertTrue(tracker.trackedIds == setOf("b"))
    }
}
