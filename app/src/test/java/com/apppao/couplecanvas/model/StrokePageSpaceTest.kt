package com.apppao.couplecanvas.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Regresión del bug por el que parte del tablero desaparecía en el teléfono
 * con pantalla distinta: las coordenadas se guardaban en píxeles del teléfono
 * que dibujaba y el otro las interpretaba contra su propio tamaño de tablero,
 * así que todo lo que caía más allá de su página quedaba recortado.
 */
class StrokePageSpaceTest {

    private fun stroke(
        sourceWidth: Int = 0,
        sourceHeight: Int = 0,
        sender: String = "device-a"
    ) = Stroke(
        points = listOf(DrawPoint(100f, 200f), DrawPoint(540f, 720f)),
        width = 10f,
        sender = sender,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        imageOffsetX = 30f,
        imageOffsetY = 40f
    )

    @Test
    fun `un trazo se reescala a la pagina del otro tablero`() {
        val mapped = stroke(sourceWidth = 1080, sourceHeight = 1440)
            .withPageSpace(pageWidth = 720, pageHeight = 960)

        assertEquals(66.6667f, mapped.points[0].x, 0.001f)
        assertEquals(133.3333f, mapped.points[0].y, 0.001f)
        assertEquals(360f, mapped.points[1].x, 0.001f)
        assertEquals(480f, mapped.points[1].y, 0.001f)
        assertEquals(6.6667f, mapped.width, 0.001f)
        assertEquals(20f, mapped.imageOffsetX, 0.001f)
        assertEquals(26.6667f, mapped.imageOffsetY, 0.001f)
        assertEquals(720, mapped.sourceWidth)
        assertEquals(960, mapped.sourceHeight)
    }

    @Test
    fun `el borde derecho de una pagina sigue dentro de la otra`() {
        val source = Stroke(
            points = listOf(DrawPoint(1080f, 1440f)),
            sourceWidth = 1080,
            sourceHeight = 1440
        )

        val mapped = source.withPageSpace(pageWidth = 660, pageHeight = 880)
        val point = mapped.points.single()

        assertEquals(660f, point.x, 0.001f)
        assertEquals(880f, point.y, 0.001f)
    }

    @Test
    fun `el centro de la pagina se mantiene centrado`() {
        val source = Stroke(
            points = listOf(DrawPoint(540f, 720f)),
            sourceWidth = 1080,
            sourceHeight = 1440
        )

        val mapped = source.withPageSpace(pageWidth = 720, pageHeight = 960)

        assertEquals(360f, mapped.points.single().x, 0.001f)
        assertEquals(480f, mapped.points.single().y, 0.001f)
    }

    @Test
    fun `mapear a la misma pagina no toca el trazo`() {
        val original = stroke(sourceWidth = 1080, sourceHeight = 1440)

        assertSame(original, original.withPageSpace(1080, 1440))
    }

    @Test
    fun `el mapeo es idempotente`() {
        val once = stroke(sourceWidth = 1080, sourceHeight = 1440)
            .withPageSpace(pageWidth = 720, pageHeight = 960)
        val twice = once.withPageSpace(pageWidth = 720, pageHeight = 960)

        assertSame(once, twice)
    }

    @Test
    fun `un trazo antiguo sin pagina se conserva`() {
        val legacy = stroke()

        assertSame(legacy, legacy.withPageSpace(pageWidth = 720, pageHeight = 960))
    }

    @Test
    fun `una pagina invalida no cambia el trazo`() {
        val original = stroke(sourceWidth = 1080, sourceHeight = 1440)

        assertSame(original, original.withPageSpace(pageWidth = 0, pageHeight = 960))
        assertSame(original, original.withPageSpace(pageWidth = 720, pageHeight = 0))
    }

    @Test
    fun `marca los trazos antiguos de la pareja con su pagina`() {
        val legacyRemote = stroke(sender = "device-b")

        val mapped = legacyRemote.withPeerPageIfLegacy(
            localPeerId = "device-a",
            peerPageWidth = 660,
            peerPageHeight = 880
        )

        assertEquals(660, mapped.sourceWidth)
        assertEquals(880, mapped.sourceHeight)
    }

    @Test
    fun `no marca los trazos propios ni los que ya traen pagina`() {
        val own = stroke(sender = "device-a")
        val alreadyMapped = stroke(sourceWidth = 720, sourceHeight = 960, sender = "device-b")

        assertSame(
            own,
            own.withPeerPageIfLegacy("device-a", 660, 880)
        )
        assertSame(
            alreadyMapped,
            alreadyMapped.withPeerPageIfLegacy("device-a", 660, 880)
        )
    }

    @Test
    fun `sin la pagina del par no se marca nada`() {
        val legacyRemote = stroke(sender = "device-b")

        assertSame(
            legacyRemote,
            legacyRemote.withPeerPageIfLegacy("device-a", 0, 0)
        )
    }

    @Test
    fun `un trazo de la pareja sin altura no se da por mapeado`() {
        val halfMapped = stroke(sourceWidth = 1080, sourceHeight = 0, sender = "device-b")

        val mapped = halfMapped.withPeerPageIfLegacy("device-a", 660, 880)

        assertEquals(660, mapped.sourceWidth)
        assertEquals(880, mapped.sourceHeight)
    }

    @Test
    fun `un lienzo con solo la marca del dia conserva su pagina al primer trazo`() {
        // Regresión: tras el reinicio diario el dibujo solo tenía el marcador;
        // el primer trazo se sellaba con la página vieja (drawing.canvasWidth)
        // pero addStroke pasaba el dibujo a la página del tablero, dejándolo
        // con otro espacio. Debía conservarse la página existente.
        val drawing = Drawing(
            strokes = listOf(
                Stroke(id = "m", tool = StrokeTool.DayMarker.key, dayKey = "2026-12-15")
            ),
            canvasWidth = 1028,
            canvasHeight = 1371
        )

        assertEquals(
            1028 to 1371,
            drawing.pageSizeForNewStroke(boardWidth = 1024, boardHeight = 1365)
        )
    }

    @Test
    fun `un lienzo sin pagina usa el tablero actual`() {
        val drawing = Drawing()

        assertEquals(
            1024 to 1365,
            drawing.pageSizeForNewStroke(boardWidth = 1024, boardHeight = 1365)
        )
    }

    @Test
    fun `el grosor se convierte y vuelve a su tamano en pantalla`() {
        // Tablero de 660 px mostrando una pagina de 1028 px: factor 0,642.
        val pageWidth = widthInPageSpace(
            width = 10f,
            pageWidth = 1028,
            pageHeight = 1371,
            boardWidth = 660,
            boardHeight = 880
        )

        assertEquals(15.5795f, pageWidth, 0.001f)
        val fitScale = minOf(660f / 1028f, 880f / 1371f)
        assertEquals(10f, pageWidth * fitScale, 0.001f)
    }

    @Test
    fun `un grosor con tamanos invalidos se conserva`() {
        assertEquals(
            10f,
            widthInPageSpace(10f, 0, 0, 660, 880),
            0.001f
        )
        assertEquals(
            10f,
            widthInPageSpace(10f, 1028, 1371, 0, 0),
            0.001f
        )
    }
}
