package com.apppao.couplecanvas.sync

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Compatibilidad del mensaje que anuncia el tamaño de página. Es la vía para
 * reescalar los trazos antiguos, guardados antes de existir `sourceWidth`.
 */
class CanvasPageSyncTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `serializa y recupera la pagina del lienzo`() {
        val message = SyncMessage(
            type = SyncMessageType.Canvas.key,
            origin = "device-a",
            canvasWidth = 1028,
            canvasHeight = 1371
        )

        val encoded = json.encodeToString(SyncMessage.serializer(), message)
        val decoded = json.decodeFromString(SyncMessage.serializer(), encoded)

        assertEquals("canvas", decoded.type)
        assertEquals(1028, decoded.canvasWidth)
        assertEquals(1371, decoded.canvasHeight)
    }

    @Test
    fun `un mensaje antiguo sin pagina decodifica a null`() {
        val decoded = json.decodeFromString(
            SyncMessage.serializer(),
            """{"type":"stroke","origin":"device-a"}"""
        )

        assertNull(decoded.canvasWidth)
        assertNull(decoded.canvasHeight)
    }

    @Test
    fun `un campo desconocido no rompe la pagina`() {
        val decoded = json.decodeFromString(
            SyncMessage.serializer(),
            """{"type":"canvas","origin":"device-a","canvasWidth":1028,"canvasHeight":1371,"extra":42}"""
        )

        assertEquals(1028, decoded.canvasWidth)
        assertEquals(1371, decoded.canvasHeight)
    }

    @Test
    fun `el tipo canvas se reconoce`() {
        assertEquals(SyncMessageType.Canvas, SyncMessageType.fromKey("canvas"))
        assertEquals(SyncMessageType.Hello, SyncMessageType.fromKey("hello"))
        assertNull(SyncMessageType.fromKey("tipo-futuro"))
    }

    @Test
    fun `el saludo de conexion viaja sin datos extra`() {
        val encoded = json.encodeToString(
            SyncMessage.serializer(),
            SyncMessage(type = SyncMessageType.Hello.key)
        )
        val decoded = json.decodeFromString(SyncMessage.serializer(), encoded)

        assertEquals("hello", decoded.type)
        assertNull(decoded.canvasWidth)
        assertNull(decoded.stroke)
    }
}
