package com.apppao.couplecanvas.sync

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests de compatibilidad del mensaje de encuadre en el canal Realtime.
 *
 * El protocolo debe seguir funcionando entre teléfonos con versiones distintas:
 * los mensajes nuevos llevan `viewport` y los antiguos lo omiten.
 */
class ViewportSyncTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `serializa y recupera el viewport`() {
        val message = SyncMessage(
            type = SyncMessageType.Viewport.key,
            origin = "device-a",
            viewport = ViewportRect(left = 0.1f, top = 0.2f, right = 0.3f, bottom = 0.4f)
        )

        val encoded = json.encodeToString(SyncMessage.serializer(), message)
        val decoded = json.decodeFromString(SyncMessage.serializer(), encoded)

        assertEquals("viewport", decoded.type)
        assertEquals(message.viewport, decoded.viewport)
    }

    @Test
    fun `un mensaje antiguo sin viewport decodifica a null`() {
        val decoded = json.decodeFromString(
            SyncMessage.serializer(),
            """{"type":"stroke","origin":"device-a"}"""
        )

        assertNull(decoded.viewport)
    }

    @Test
    fun `un campo desconocido no rompe la decodificacion`() {
        val decoded = json.decodeFromString(
            SyncMessage.serializer(),
            """{"type":"viewport","origin":"device-a","viewport":{"left":0.0,"top":0.0,"right":1.0,"bottom":1.0},"extra":42}"""
        )

        assertEquals(1f, decoded.viewport!!.right, 0.001f)
    }

    @Test
    fun `serializa y recupera el nombre`() {
        val message = SyncMessage(
            type = SyncMessageType.Profile.key,
            origin = "device-a",
            name = "Juli"
        )

        val encoded = json.encodeToString(SyncMessage.serializer(), message)
        val decoded = json.decodeFromString(SyncMessage.serializer(), encoded)

        assertEquals("profile", decoded.type)
        assertEquals("Juli", decoded.name)
    }

    @Test
    fun `un mensaje antiguo sin nombre decodifica a null`() {
        val decoded = json.decodeFromString(
            SyncMessage.serializer(),
            """{"type":"stroke","origin":"device-a"}"""
        )

        assertNull(decoded.name)
    }
}
