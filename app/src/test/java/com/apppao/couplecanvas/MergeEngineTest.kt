package com.apppao.couplecanvas

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.isDayMarker
import com.apppao.couplecanvas.sync.MergeEngine
import com.apppao.couplecanvas.sync.ROOM_DAY_ZONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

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
        val result = MergeEngine.mergeRemoteStroke(local, stroke("a", 99L))
        assertEquals(ids(local), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke ordena por createdAt`() {
        val local = listOf(stroke("a", 10L))
        val result = MergeEngine.mergeRemoteStroke(local, stroke("b", 5L))
        assertEquals(listOf("b", "a"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke con marcador de dia nuevo archiva y conserva lo reciente`() {
        val zone = ZoneId.systemDefault()
        val newStart = MergeEngine.startOfDayMs("2001-01-02", zone)
        val oldMarker = stroke("m-old", newStart - 1, tool = "day_marker", dayKey = "2001-01-01")
        val old = stroke("old", newStart - 1)
        val recent = stroke("recent", newStart + 100)
        val local = listOf(oldMarker, old, recent)
        val newMarker = stroke("m-new", newStart, tool = "day_marker", dayKey = "2001-01-02")

        val result = MergeEngine.mergeRemoteStroke(local, newMarker, zone = zone)

        assertEquals(listOf("m-new", "recent"), ids(result.strokes))
        assertEquals(listOf("recent"), ids(result.toSend))
        assertEquals(listOf("old"), result.toUndo)
        assertEquals(setOf("recent"), result.pendingIds)
        // El día anterior se archiva con su marcador y los trazos viejos.
        assertEquals(listOf("m-old", "old"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `mergeRemoteStroke ignora un marcador de dia anterior`() {
        val current = stroke("m", 1_000_000L, tool = "day_marker", dayKey = "2001-01-02")
        val older = stroke("m-old", 1_000_000L, tool = "day_marker", dayKey = "2001-01-01")

        val result = MergeEngine.mergeRemoteStroke(listOf(current), older)

        assertEquals(listOf("m"), ids(result.strokes))
    }

    @Test
    fun `el corte del dia sale del dayKey del marcador y no del reloj del receptor`() {
        // Regresión: el receptor aún cree que es el día anterior (reloj atrasado)
        // y antes el corte se calculaba con SU reloj, así que los trazos del día
        // anterior se "conservaban" y se mezclaban con el nuevo día. Ahora el
        // corte es el inicio del día que anuncia el marcador.
        val zone = ZoneId.systemDefault()
        val newStart = MergeEngine.startOfDayMs("2001-01-02", zone)
        val oldMarker = stroke("m-old", newStart - 1, tool = "day_marker", dayKey = "2001-01-01")
        val old = stroke("old", newStart - 1)
        val recent = stroke("recent", newStart + 1)
        val local = listOf(oldMarker, old, recent)
        // createdAt 0 no es plausible: se usa el inicio local del día del dayKey.
        val newMarker = stroke("m-new", 0L, tool = "day_marker", dayKey = "2001-01-02")

        val result = MergeEngine.mergeRemoteStroke(local, newMarker, zone = zone)

        assertEquals(listOf("m-new", "recent"), ids(result.strokes))
        assertEquals(listOf("old"), result.toUndo)
        assertEquals(listOf("m-old", "old"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `el corte es el inicio global del dia aunque el marcador sea de otra zona`() {
        // Una marca heredada con la medianoche del emisor no debe adelantar el
        // corte: el día de la sala empieza a la medianoche de Colombia.
        val legacyStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val globalStart = MergeEngine.startOfDayMs("2001-01-02", ROOM_DAY_ZONE)
        val oldMarker = marker("m-old", "2001-01-01")
        val before = stroke("antes", globalStart - 1_000L)
        val after = stroke("despues", globalStart + 1_000L)
        val newMarker = stroke(
            "m-new",
            legacyStart,
            tool = "day_marker",
            dayKey = "2001-01-02"
        )

        val result = MergeEngine.mergeRemoteStroke(
            listOf(oldMarker, before, after),
            newMarker,
            zone = ROOM_DAY_ZONE
        )

        assertEquals(listOf("m-new", "despues"), ids(result.strokes))
        assertEquals(listOf("antes"), result.toUndo)
    }

    @Test
    fun `un createdAt absurdo del marcador cae al inicio local del dia`() {
        val zone = ZoneId.systemDefault()
        val start = MergeEngine.startOfDayMs("2001-01-02", zone)
        val local = listOf(stroke("old", start - 1))

        // Un reloj muy mal (años de diferencia) no debe archivar de menos o de más.
        val marker = stroke("m-new", start + 400L * 24L * 60L * 60L * 1000L, tool = "day_marker", dayKey = "2001-01-02")
        val result = MergeEngine.mergeRemoteStroke(local, marker, zone = zone)

        assertEquals(listOf("m-new"), ids(result.strokes))
        assertEquals(listOf("old"), result.toUndo)
    }

    @Test
    fun `startOfDayMs con dayKey invalido devuelve 0`() {
        assertEquals(0L, MergeEngine.startOfDayMs("no-es-fecha"))
    }

    @Test
    fun `un marcador con dayKey invalido no dispara rollover`() {
        // Regresión: "???" gana la comparación lexicográfica y antes reemplazaba
        // el marcador válido, reenviaba todo y dejaba un marcador corrupto.
        val local = listOf(stroke("a", 5L), stroke("b", 6L))
        val marker = stroke("m", 0L, tool = "day_marker", dayKey = "???")
        val result = MergeEngine.mergeRemoteStroke(local, marker)

        assertEquals(listOf("a", "b"), ids(result.strokes))
        assertNull(result.pendingIds)
        assertTrue(result.toSend.isEmpty())
        assertNull(result.archiveStrokes)
    }

    @Test
    fun `archiveDayFor usa el dia del marcador reemplazado`() {
        val old = listOf(
            stroke("m-old", 1L, tool = "day_marker", dayKey = "2001-01-01"),
            stroke("a", 2L)
        )

        assertEquals("2001-01-01", MergeEngine.archiveDayFor(old, fallbackDay = "2001-01-02"))
    }

    @Test
    fun `archiveDayFor con marcador corrupto usa el dia entrante`() {
        // Un marcador local corrupto no debe dar nombre al archivo del día.
        val old = listOf(
            stroke("m-old", 1L, tool = "day_marker", dayKey = "???"),
            stroke("a", 2L)
        )

        assertEquals("2001-01-02", MergeEngine.archiveDayFor(old, fallbackDay = "2001-01-02"))
    }

    @Test
    fun `archiveDayFor sin marcador ni dia valido devuelve null`() {
        assertNull(MergeEngine.archiveDayFor(listOf(stroke("a", 1L)), fallbackDay = null))
        assertNull(MergeEngine.archiveDayFor(listOf(stroke("a", 1L)), fallbackDay = "???"))
    }

    // ── mergeHistory ──────────────────────────────────────────────────────────

    @Test
    fun `mergeHistory primera vez comparte todo lo local`() {
        val local = listOf(stroke("a", 1L), stroke("b", 2L))
        val result = MergeEngine.mergeHistory(local, emptyList(), emptySet(), null, false)

        assertEquals(ids(local), ids(result.strokes))
        assertEquals(ids(local), ids(result.toSend))
        assertEquals(true, result.initialized)
    }

    @Test
    fun `mergeHistory sala vacia e inicializada sin pendientes limpia el lienzo`() {
        // Con lápidas duraderas (Tier B), "vacío" en el servidor significa una
        // limpieza real, así que el cliente debe reflejarla.
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeHistory(local, emptyList(), emptySet(), null, true)

        assertTrue(result.strokes.isEmpty())
    }

    @Test
    fun `mergeHistory sala vacia con pendientes conserva lo pendiente`() {
        val local = listOf(stroke("pending", 1L), stroke("confirmed", 2L))
        val result = MergeEngine.mergeHistory(local, emptyList(), setOf("pending"), null, true)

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

        val result = MergeEngine.mergeHistory(local, remote, setOf("pending"), null, true)

        assertEquals(listOf("r1", "r2", "pending"), ids(result.strokes))
        assertEquals(listOf("pending"), ids(result.toSend))
    }

    @Test
    fun `mergeHistory no re-anade un trazo en deletedIds`() {
        // El fetch devuelve un trazo que este teléfono deshizo/limpió: se ignora
        // y se reporta para reenviar su borrado al servidor.
        val remote = listOf(stroke("a", 1L), stroke("b", 2L))
        val result = MergeEngine.mergeHistory(
            emptyList(), remote, emptySet(), null, true, deletedIds = setOf("a")
        )
        assertEquals(listOf("b"), ids(result.strokes))
        assertEquals(listOf("a"), result.toDelete)
    }

    @Test
    fun `mergeHistory reporta lapidas aunque todo el remoto este borrado`() {
        // Regresión: un undo local que no llegó al servidor dejaba el trazo
        // vivo en el otro teléfono porque, al quedar vacío el remoto filtrado,
        // no se reenviaba el delete.
        val remote = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeHistory(
            emptyList(), remote, emptySet(), null, true, deletedIds = setOf("a")
        )
        assertTrue(result.strokes.isEmpty())
        assertEquals(listOf("a"), result.toDelete)
    }

    @Test
    fun `mergeHistory descarta un pendiente que ya esta en remoto`() {
        val now = 100_000L
        val local = listOf(stroke("x", now - 50))
        val remote = listOf(stroke("x", now - 50))

        val result = MergeEngine.mergeHistory(local, remote, setOf("x"), null, true)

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
        val result = MergeEngine.mergeHistory(emptyList(), remote, emptySet(), null, true)

        assertEquals(listOf("s1", "s2"), ids(result.strokes))
    }

    @Test
    fun `mergeHistory coloca los pendientes sin seq al final`() {
        val now = 1_000L
        val local = listOf(stroke("pending", createdAt = 1L, seq = 0L))
        val remote = listOf(stroke("confirmed", createdAt = 999L, seq = 1L))

        val result = MergeEngine.mergeHistory(local, remote, setOf("pending"), null, true)

        // El pendiente (seq == 0) va al final, encima del confirmado.
        assertEquals(listOf("confirmed", "pending"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke con seq 0 va encima de los confirmados`() {
        val local = listOf(stroke("confirmed", createdAt = 999L, seq = 1L))
        val result = MergeEngine.mergeRemoteStroke(local, stroke("nueva", createdAt = 1L, seq = 0L))

        assertEquals(listOf("confirmed", "nueva"), ids(result.strokes))
    }

    @Test
    fun `mergeRemoteStroke ignora un trazo en deletedIds`() {
        // El otro teléfono reenvía un trazo que aquí ya se deshizo/limpió.
        val local = listOf(stroke("a", 1L))
        val result = MergeEngine.mergeRemoteStroke(
            local, stroke("b", 2L), deletedIds = setOf("b")
        )
        assertEquals(listOf("a"), ids(result.strokes))
    }

    // ── preservePageStamps ────────────────────────────────────────────────────

    @Test
    fun `preservePageStamps conserva la pagina local frente a un fetch antiguo`() {
        // Regresión: al abrir la app sin la pareja conectada, el servidor
        // devuelve el trazo antiguo sin sourceWidth. Reemplazar la copia local
        // hacía reaparecer el recorte en el tablero pequeño.
        val local = listOf(
            stroke("a", 1L).copy(sourceWidth = 1028, sourceHeight = 1371)
        )
        val remote = listOf(stroke("a", 1L))

        val result = MergeEngine.preservePageStamps(local, remote)

        assertEquals(1028, result.single().sourceWidth)
        assertEquals(1371, result.single().sourceHeight)
    }

    @Test
    fun `preservePageStamps traslada solo la marca y respeta el resto del servidor`() {
        // El fetch puede traer campos más nuevos (seq, imageUrl) sin la marca.
        // Se conserva la marca local, pero el resto lo manda el servidor.
        val local = listOf(
            stroke("a", 1L).copy(
                sourceWidth = 1028,
                sourceHeight = 1371,
                imageBase64 = "base64-local"
            )
        )
        val remote = listOf(
            stroke("a", 1L, seq = 42L).copy(imageUrl = "https://example/x.jpg")
        )

        val result = MergeEngine.preservePageStamps(local, remote).single()

        assertEquals(1028, result.sourceWidth)
        assertEquals(1371, result.sourceHeight)
        assertEquals(42L, result.seq)
        assertEquals("https://example/x.jpg", result.imageUrl)
        assertNull(result.imageBase64)
    }

    @Test
    fun `preservePageStamps usa la pagina que trae el servidor`() {
        val local = listOf(
            stroke("a", 1L).copy(sourceWidth = 1028, sourceHeight = 1371)
        )
        val remote = listOf(
            stroke("a", 1L).copy(sourceWidth = 660, sourceHeight = 880)
        )

        val result = MergeEngine.preservePageStamps(local, remote)

        assertEquals(660, result.single().sourceWidth)
        assertEquals(880, result.single().sourceHeight)
    }

    @Test
    fun `preservePageStamps deja intactos los trazos nuevos del servidor`() {
        val local = listOf(stroke("a", 1L).copy(sourceWidth = 1028, sourceHeight = 1371))
        val newRemote = stroke("b", 2L)

        val result = MergeEngine.preservePageStamps(local, listOf(newRemote))

        assertEquals(0, result.single().sourceWidth)
        assertEquals(0, result.single().sourceHeight)
    }

    @Test
    fun `mergeHistory conserva la pagina local al abrir sin la pareja`() {
        val stamped = stroke("a", 1L).copy(sourceWidth = 1028, sourceHeight = 1371)
        val remote = MergeEngine.preservePageStamps(
            listOf(stamped),
            listOf(stroke("a", 1L))
        )

        val result = MergeEngine.mergeHistory(
            local = listOf(stamped),
            remote = remote,
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true
        )

        assertEquals(1028, result.strokes.single().sourceWidth)
        assertEquals(1371, result.strokes.single().sourceHeight)
    }

    // ── Cambio de día entre teléfonos con husos distintos ───────────────────

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun marker(id: String, day: String): Stroke = stroke(
        id = id,
        createdAt = MergeEngine.startOfDayMs(day, madrid),
        tool = "day_marker",
        dayKey = day
    )

    @Test
    fun `un fetch con el dia adelantado conserva y reenvia los trazos del dia nuevo`() {
        // Regresión: el otro teléfono reinició el día (23:00 UTC, su medianoche)
        // mientras este estaba desconectado. El servidor ya no tiene los trazos
        // propios posteriores al corte; antes se descartaban al hacer fetch.
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val before = stroke("before", newStart - 1_000L)
        val after = stroke("after", newStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(oldMarker, before, after),
            remote = listOf(newMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new", "after"), ids(result.strokes))
        assertEquals(listOf("after"), ids(result.toSend))
        // Lo anterior al corte se archiva, no se pierde.
        assertEquals(listOf("m-old", "before"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `un fetch con el dia atrasado restaura la marca local y sus trazos nuevos`() {
        // Regresión: un cliente viejo reinició hacia atrás y dejó el servidor en
        // el día anterior. La marca local más nueva debe mandar y sus trazos
        // posteriores al corte deben volver a subirse.
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val before = stroke("before", newStart - 1_000L)
        val after = stroke("after", newStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(newMarker, before, after),
            remote = listOf(oldMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new", "after"), ids(result.strokes))
        assertEquals(listOf("after"), ids(result.toSend))
        assertEquals("m-new", result.toStartDay?.id)
        assertEquals(listOf("m-old", "before"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `un fetch del mismo dia no resucita un trazo borrado por la pareja`() {
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val currentMarker = marker("day-2001-01-02", "2001-01-02")
        val deletedByPeer = stroke("borrado", newStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(currentMarker, deletedByPeer),
            remote = listOf(currentMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            zone = madrid
        )

        assertEquals(listOf("day-2001-01-02"), ids(result.strokes))
        assertTrue(result.toSend.isEmpty())
    }

    @Test
    fun `no se reenvia un trazo del dia nuevo si este telefono lo borro`() {
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val after = stroke("after", newStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(oldMarker, after),
            remote = listOf(newMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            deletedIds = setOf("after"),
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new"), ids(result.strokes))
        assertTrue(result.toSend.isEmpty())
    }

    @Test
    fun `un pendiente del dia nuevo no se duplica al conservarlo por el cambio de dia`() {
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val after = stroke("after", newStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(oldMarker, after),
            remote = listOf(newMarker),
            pendingIds = setOf("after"),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new", "after"), ids(result.strokes))
        assertEquals(listOf("after"), ids(result.toSend))
    }

    @Test
    fun `un fetch con el dia adelantado no resucita trazos ajenos`() {
        // Si el otro teléfono los borró, su ausencia en el servidor es una
        // lápida, no una pérdida del reinicio: no se reenvían.
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val partnerAfter = stroke("partner", newStart + 1_000L)
            .copy(sender = "device-b")

        val result = MergeEngine.mergeHistory(
            local = listOf(oldMarker, partnerAfter),
            remote = listOf(newMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new"), ids(result.strokes))
        assertTrue(result.toSend.isEmpty())
    }

    @Test
    fun `un pendiente anterior al corte se archiva y no pasa al dia nuevo`() {
        val newStart = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val newMarker = marker("m-new", "2001-01-02")
        val before = stroke("before", newStart - 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(oldMarker, before),
            remote = listOf(newMarker),
            pendingIds = setOf("before"),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = madrid
        )

        assertEquals(listOf("m-new"), ids(result.strokes))
        assertTrue(result.toSend.isEmpty())
        assertEquals(listOf("m-old", "before"), ids(result.archiveStrokes.orEmpty()))
    }

    @Test
    fun `toStartDay repone el createdAt global del marcador heredado`() {
        // Una marca guardada con la medianoche de España (23:00 UTC) no puede
        // reenviarse tal cual: el servidor la rechazaría por no ser la hora
        // global de Colombia.
        val legacyCreated = MergeEngine.startOfDayMs("2001-01-02", madrid)
        val oldMarker = marker("m-old", "2001-01-01")
        val localMarker = stroke(
            id = "m-new",
            createdAt = legacyCreated,
            tool = "day_marker",
            dayKey = "2001-01-02"
        )
        val globalStart = MergeEngine.startOfDayMs("2001-01-02", ROOM_DAY_ZONE)
        val after = stroke("after", globalStart + 1_000L)

        val result = MergeEngine.mergeHistory(
            local = listOf(localMarker, after),
            remote = listOf(oldMarker),
            pendingIds = emptySet(),
            pendingDayResetMarkerId = null,
            initialized = true,
            localPeerId = "device-a",
            zone = ROOM_DAY_ZONE
        )

        assertEquals(globalStart, result.toStartDay?.createdAt)
        assertEquals(
            globalStart,
            result.strokes.first { it.isDayMarker }.createdAt
        )
        assertEquals(listOf("after"), ids(result.toSend))
    }
}
