package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.forSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tests de `Stroke.forSync()`: base64 fuera del canal cuando ya hay URL. */
class StrokeForSyncTest {

    @Test
    fun `forSync quita el base64 cuando hay URL`() {
        val stroke = Stroke(id = "a", imageBase64 = "AAAA", imageUrl = "https://x/y.jpg")
        val sync = stroke.forSync()

        assertNull(sync.imageBase64)
        assertEquals("https://x/y.jpg", sync.imageUrl)
        // El original no se modifica (sigue sirviendo para renderizar en local).
        assertEquals("AAAA", stroke.imageBase64)
    }

    @Test
    fun `forSync conserva el base64 si aun no hay URL`() {
        val stroke = Stroke(id = "a", imageBase64 = "AAAA", imageUrl = null)
        assertEquals("AAAA", stroke.forSync().imageBase64)
    }

    @Test
    fun `forSync no toca un trazo sin imagen`() {
        val stroke = Stroke(id = "a", tool = "brush")
        assertEquals(stroke, stroke.forSync())
    }
}
