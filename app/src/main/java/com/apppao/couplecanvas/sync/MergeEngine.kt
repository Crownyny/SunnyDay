package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.hasSourcePage
import com.apppao.couplecanvas.model.isDayMarker
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lógica **pura** de convergencia del lienzo: sin Android, sin corrutinas y sin
 * I/O. Recibe el estado local y los datos remotos y devuelve el nuevo estado
 * junto con las acciones que debe ejecutar quien la invoque (reenviar trazos,
 * deshacer en el servidor o archivar un día anterior).
 *
 * Extraído de `PaoViewModel`. El orden de dibujo es [StrokeDrawOrder]: por
 * secuencia del servidor (`seq`) y, para los trazos aún sin secuencia, por
 * `createdAt`. El borrado durable (lápidas) y el orden total viven en el
 * servidor (Tier B).
 */
object MergeEngine {

    /** Resultado de aplicar una operación remota o una fusión de historial. */
    data class MergeResult(
        val strokes: List<Stroke>,
        /** Trazos que deben reenviarse al servidor (p. ej. pendientes que sobreviven). */
        val toSend: List<Stroke> = emptyList(),
        /** Ids que deben deshacerse (borrarse) en el servidor. */
        val toUndo: List<String> = emptyList(),
        /** Trazos de un día anterior que deben archivarse, si procede. */
        val archiveStrokes: List<Stroke>? = null,
        /**
         * Marcador local que debe restaurarse con `pao_start_day` (el servidor
         * se quedó en un día anterior). No se envía como trazo normal: el
         * reinicio debe hacer su corte atómico.
         */
        val toStartDay: Stroke? = null,
        /** Nuevo conjunto de ids pendientes; `null` = no tocar el actual. */
        val pendingIds: Set<String>? = null,
        /** Nueva marca de «sala inicializada»; `null` = no tocar la actual. */
        val initialized: Boolean? = null,
        /**
         * Ids que siguen vivos en el servidor sin que se hubiera propagado su
         * borrado local (lápida): deben reenviarse como delete.
         */
        val toDelete: List<String> = emptyList()
    )

    private fun unchanged(strokes: List<Stroke>) = MergeResult(strokes = strokes)

    /**
     * Instante de inicio del día local `dayKey` en milisegundos.
     *
     * Devuelve 0 si el formato es inválido, de modo que el merge conserva el
     * contenido (mejor conservar de más que perder trazos por un día corrupto).
     */
    fun startOfDayMs(dayKey: String, zone: ZoneId = ROOM_DAY_ZONE): Long =
        runCatching {
            LocalDate.parse(dayKey).atStartOfDay(zone).toInstant().toEpochMilli()
        }.getOrDefault(0L)

    /**
     * Instante de corte para el día [dayKey]: su inicio en la zona global de
     * la sala ([ROOM_DAY_ZONE]).
     *
     * No se usa el `createdAt` del marcador porque las marcas guardadas por
     * versiones antiguas apuntan a la medianoche local de cada teléfono; el
     * día de la sala ya es global y debe cortarse siempre en el mismo instante.
     */
    private fun dayCutoffMs(dayKey: String, zone: ZoneId): Long =
        startOfDayMs(dayKey, zone)

    /**
     * Día con el que archivar el snapshot reemplazado por un marcador más
     * reciente.
     *
     * Usa el `dayKey` del marcador reemplazado si es una fecha válida; si está
     * corrupto, cae al día entrante válido. No se compara con la fecha del
     * receptor: con relojes desfasados este teléfono puede seguir en el día
     * anterior, y comparar con «hoy» bloquearía el archivado.
     */
    fun archiveDayFor(oldStrokes: List<Stroke>, fallbackDay: String?): String? {
        val superseded = oldStrokes.lastOrNull { it.isDayMarker }?.dayKey
        return if (superseded != null && isIsoDay(superseded)) {
            superseded
        } else {
            fallbackDay?.takeIf(::isIsoDay)
        }
    }

    /** `true` si [value] es una fecha ISO `yyyy-MM-dd` válida. */
    private fun isIsoDay(value: String): Boolean =
        runCatching { LocalDate.parse(value) }.isSuccess

    /** Marcador del día más reciente de la lista, o `null` si no hay válido. */
    private fun latestDayMarker(strokes: List<Stroke>): Stroke? =
        strokes
            .filter { it.isDayMarker }
            .mapNotNull { marker ->
                marker.dayKey?.takeIf(::isIsoDay)?.let { day -> marker to day }
            }
            .maxByOrNull { it.second }
            ?.first

    /**
     * Repone el `createdAt` del marcador al inicio global de su día. Las marcas
     * guardadas por versiones antiguas apuntan a la medianoche local y el
     * servidor las rechazaría con la hora global.
     */
    private fun Stroke.normalizedForRoomDay(zone: ZoneId): Stroke {
        val day = dayKey ?: return this
        return copy(createdAt = startOfDayMs(day, zone))
    }

    /** Aplica un `undo` remoto: elimina el trazo por id, si existe. */
    fun mergeRemoteUndo(local: List<Stroke>, strokeId: String): MergeResult {
        if (local.none { it.id == strokeId }) return unchanged(local)
        return MergeResult(strokes = local.filterNot { it.id == strokeId })
    }

    /**
     * Aplica un `clear` remoto. Conserva los trazos propios aún pendientes de
     * subir y borra el resto. Si no queda nada, el lienzo queda vacío.
     */
    fun mergeRemoteClear(
        local: List<Stroke>,
        pendingIds: Set<String>,
        pendingDayResetMarkerId: String?
    ): MergeResult {
        val retained = pendingIds.intersect(local.mapTo(HashSet()) { it.id })
        val keep = local.filter { it.id in retained }
        return if (keep.isEmpty()) {
            MergeResult(strokes = emptyList(), pendingIds = retained)
        } else {
            MergeResult(
                strokes = keep,
                toSend = keep.filterNot { it.id == pendingDayResetMarkerId },
                pendingIds = retained
            )
        }
    }

    /**
     * Aplica un trazo remoto. Gestiona el caso especial del marcador de día:
     * si llega un marcador de un día más reciente, archiva lo anterior y
     * conserva solo lo dibujado desde el inicio de ese día (el que anuncia el
     * marcador, no el reloj del receptor).
     */
    fun mergeRemoteStroke(
        local: List<Stroke>,
        stroke: Stroke,
        deletedIds: Set<String> = emptySet(),
        zone: ZoneId = ROOM_DAY_ZONE
    ): MergeResult {
        // Un trazo borrado/deshecho localmente no debe resucitar por un reenvío.
        if (stroke.id in deletedIds) return unchanged(local)
        if (local.any { it.id == stroke.id }) return unchanged(local)

        if (stroke.isDayMarker) {
            val newDay = stroke.dayKey
            // Un marcador sin fecha ISO válida no debe disparar un rollover: la
            // comparación lexicográfica haría ganar a "???" y reenviar todo.
            if (newDay == null || !isIsoDay(newDay)) return unchanged(local)
            val currentDay = local.lastOrNull { it.isDayMarker }?.dayKey
                ?.takeIf(::isIsoDay)
            if (currentDay == null || newDay > currentDay) {
                // El corte es el inicio del día que anuncia el marcador, no el
                // reloj del receptor. Si el otro teléfono ya cambió de día y este
                // aún no, se archiva igualmente lo del día anterior (antes se
                // mezclaba con el nuevo porque el corte salía del reloj local).
                val cutoff = dayCutoffMs(newDay, zone)
                val keep = local.filter { !it.isDayMarker && it.createdAt >= cutoff }
                val oldStrokes = local.filter { it.isDayMarker || it.createdAt < cutoff }
                return MergeResult(
                    strokes = listOf(stroke) + keep,
                    toSend = keep,
                    toUndo = oldStrokes.filter { !it.isDayMarker }.map { it.id },
                    archiveStrokes = oldStrokes,
                    pendingIds = keep.mapTo(HashSet()) { it.id }
                )
            }
            if (newDay < currentDay) {
                return unchanged(local)
            }
            // Mismo día (o marcador local corrupto ya reemplazado arriba): no
            // hay rollover. El id del marcador es determinista
            // (`day-{room}-{day}`), así que el guard de id duplicado lo ignora.
        }

        return MergeResult(strokes = (local + stroke).sortedWith(StrokeDrawOrder))
    }

    /**
     * Conserva la marca de página local cuando el fetch trae el mismo trazo sin
     * ella.
     *
     * El servidor guarda las coordenadas absolutas de los trazos antiguos. Si
     * este teléfono ya las reescaló con la página anunciada por la pareja, un
     * fetch posterior (por ejemplo, al abrir la app sin la pareja conectada)
     * no debe reemplazarlas por la versión sin `sourceWidth`: eso haría
     * reaparecer el recorte. Si el servidor ya trae su propia página, esa manda.
     */
    fun preservePageStamps(local: List<Stroke>, remote: List<Stroke>): List<Stroke> {
        if (local.isEmpty() || remote.isEmpty()) return remote
        val localById = local.associateBy { it.id }
        return remote.map { remoteStroke ->
            val localStroke = localById[remoteStroke.id]
            if (localStroke != null && localStroke.hasSourcePage && !remoteStroke.hasSourcePage) {
                // Solo se traslada la marca: el resto de campos del servidor
                // (seq, imageUrl, puntos) sigue siendo la fuente de verdad.
                remoteStroke.copy(
                    sourceWidth = localStroke.sourceWidth,
                    sourceHeight = localStroke.sourceHeight
                )
            } else {
                remoteStroke
            }
        }
    }

    /**
     * Fusión del historial remoto (respuesta a `pao_get_strokes_seq`).
     *
     * Ordena por [StrokeDrawOrder]: los trazos del servidor por su `seq` y los
     * pendientes (sin secuencia) al final. Así el orden ya no depende del reloj
     * del cliente (B1).
     */
    fun mergeHistory(
        local: List<Stroke>,
        remote: List<Stroke>,
        pendingIds: Set<String>,
        pendingDayResetMarkerId: String?,
        initialized: Boolean,
        deletedIds: Set<String> = emptySet(),
        localPeerId: String = "",
        zone: ZoneId = ROOM_DAY_ZONE
    ): MergeResult {
        // Nunca se re-añade un trazo que este dispositivo borró/deshizo/limpió,
        // aunque el fetch devuelva una vista anterior o el otro teléfono lo
        // reenvíe. Es el complemento cliente de las lápidas del servidor.
        val liveLocal = local.filter { it.id !in deletedIds }
        val remoteFiltered = remote.filter { it.id !in deletedIds }
        val toDelete = remote
            .filter { it.id in deletedIds }
            .map { it.id }
            .distinct()

        if (remoteFiltered.isEmpty()) {
            if (!initialized) {
                // Primera vez en la sala: se comparte todo lo local.
                return MergeResult(
                    strokes = liveLocal,
                    toSend = liveLocal,
                    initialized = true,
                    toDelete = toDelete
                )
            }
            val retained = pendingIds.intersect(liveLocal.mapTo(HashSet()) { it.id })
            val keep = liveLocal.filter { it.id in retained }
            val resultStrokes = when {
                keep.isNotEmpty() -> keep
                // Sala vacía en el servidor: con lápidas duraderas (Tier B),
                // "vacío" significa limpieza real, así que el servidor manda.
                liveLocal.isNotEmpty() -> emptyList()
                else -> liveLocal
            }
            return MergeResult(
                strokes = resultStrokes,
                toSend = if (keep.isNotEmpty()) {
                    keep.filterNot { it.id == pendingDayResetMarkerId }
                } else {
                    emptyList()
                },
                pendingIds = retained,
                toDelete = toDelete
            )
        }

        val localMarker = latestDayMarker(liveLocal)
        val remoteMarker = latestDayMarker(remoteFiltered)
        val localDay = localMarker?.dayKey
        val remoteDay = remoteMarker?.dayKey
        val dayMismatch = localMarker != null &&
            remoteMarker != null &&
            localDay != remoteDay
        val localDayIsNewer = dayMismatch && localDay!! > remoteDay!!
        val newerMarker = when {
            !dayMismatch -> null
            localDayIsNewer -> localMarker?.normalizedForRoomDay(zone)
            else -> remoteMarker
        }
        // Si la marca local es más nueva, el servidor se quedó en un día
        // anterior (p. ej. un reinicio hacia atrás de una versión vieja). Se
        // descarta esa marca remota y se restaura la local.
        val remoteWithoutOldMarker = if (localDayIsNewer) {
            remoteFiltered.filterNot {
                it.isDayMarker && (it.dayKey ?: "") < localDay!!
            }
        } else {
            remoteFiltered
        }
        // Con días distintos manda el más nuevo: los trazos remotos del día
        // anterior ya están archivados y no deben volver al lienzo actual.
        val cutoff = if (dayMismatch) {
            dayCutoffMs(newerMarker!!.dayKey!!, zone)
        } else {
            null
        }
        val liveRemote = if (cutoff == null) {
            remoteWithoutOldMarker
        } else {
            remoteWithoutOldMarker.filter {
                it.isDayMarker || it.createdAt >= cutoff
            }
        }
        val remoteIds = liveRemote.mapTo(HashSet()) { it.id }

        // En el MISMO día se conservan/reenvían solo los trazos propios aún sin
        // confirmar (pendingUploads). No se reenvían "recientes" ajenos: si el
        // otro teléfono los deshizo, reenviarlos los resucitaría (el upsert
        // quita la lápida). Con un cambio de día sí se conservan los propios
        // posteriores al corte, que es el caso de `rolloverKept`.
        val pending = liveLocal.filter {
            it.id !in remoteIds &&
                it.id in pendingIds &&
                it.id != pendingDayResetMarkerId &&
                (cutoff == null || it.createdAt >= cutoff)
        }

        // Con un cambio de día entre el estado local y el servidor, los trazos
        // propios posteriores al corte pudieron borrarse en el reinicio del
        // otro teléfono mientras este estaba desconectado. Se conservan y se
        // reenvían; los anteriores al corte pertenecen al día archivado y no
        // se resucitan.
        val rolloverKept = if (cutoff != null) {
            liveLocal.filter { stroke ->
                val ownStroke = localPeerId.isBlank() ||
                    stroke.sender == localPeerId ||
                    stroke.sender.isBlank()
                !stroke.isDayMarker &&
                    ownStroke &&
                    stroke.id !in remoteIds &&
                    stroke.id != pendingDayResetMarkerId &&
                    stroke.createdAt >= cutoff
            }
        } else {
            emptyList()
        }
        val localMarkerForState = if (localDayIsNewer) {
            localMarker?.normalizedForRoomDay(zone)
        } else {
            null
        }
        val toStartDay = localMarkerForState?.takeIf {
            it.id != pendingDayResetMarkerId
        }
        val toSend = (pending + rolloverKept).distinctBy { it.id }
        val merged = (
            liveRemote +
                rolloverKept +
                pending +
                listOfNotNull(localMarkerForState)
            )
            .distinctBy { it.id }
            .sortedWith(StrokeDrawOrder)
        // Con un día distinto, lo local anterior al corte es el dibujo que se
        // cierra. Debe archivarse antes de quitarlo del lienzo: si este
        // teléfono estaba desconectado, aún no lo había archivado. Si el
        // servidor se quedó atrás, su marca vieja identifica el día a cerrar.
        val archiveStrokes = if (dayMismatch && cutoff != null) {
            if (localDayIsNewer) {
                listOfNotNull(remoteMarker) +
                    liveLocal.filter { !it.isDayMarker && it.createdAt < cutoff }
            } else {
                liveLocal.filter { it.isDayMarker || it.createdAt < cutoff }
            }
        } else {
            null
        }
        return MergeResult(
            strokes = merged,
            toSend = toSend,
            archiveStrokes = archiveStrokes,
            toStartDay = toStartDay,
            initialized = true,
            toDelete = toDelete
        )
    }
}

/**
 * Orden de dibujo definitivo: primero por secuencia del servidor (`seq`,
 * creciente); los trazos aún sin secuencia (`seq == 0`, recién dibujados o
 * pendientes de subir) van al final (arriba), desempatando por `createdAt`.
 * Sustituye al orden por reloj del cliente, que causaba z-order erróneo (B1).
 */
val StrokeDrawOrder: Comparator<Stroke> =
    compareBy<Stroke> { it.seq == 0L }
        .thenBy { it.seq }
        .thenBy { it.createdAt }
