package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.isDayMarker
import java.time.Instant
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
        /** Nuevo conjunto de ids pendientes; `null` = no tocar el actual. */
        val pendingIds: Set<String>? = null,
        /** Nueva marca de «sala inicializada»; `null` = no tocar la actual. */
        val initialized: Boolean? = null
    )

    private fun unchanged(strokes: List<Stroke>) = MergeResult(strokes = strokes)

    /** Instante de inicio del día local en ms, derivado de [now] (determinista en tests). */
    fun startOfTodayMs(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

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
     * conserva solo lo dibujado desde el inicio del día local.
     */
    fun mergeRemoteStroke(
        local: List<Stroke>,
        stroke: Stroke,
        startOfTodayMs: Long,
        deletedIds: Set<String> = emptySet()
    ): MergeResult {
        // Un trazo borrado/deshecho localmente no debe resucitar por un reenvío.
        if (stroke.id in deletedIds) return unchanged(local)
        if (local.any { it.id == stroke.id }) return unchanged(local)

        if (stroke.isDayMarker) {
            val currentDay = local.lastOrNull { it.isDayMarker }?.dayKey
            val newDay = stroke.dayKey
            if (newDay != null && (currentDay == null || newDay > currentDay)) {
                val keep = local.filter { !it.isDayMarker && it.createdAt >= startOfTodayMs }
                val oldStrokes = local.filter { it.isDayMarker || it.createdAt < startOfTodayMs }
                return MergeResult(
                    strokes = listOf(stroke) + keep,
                    toSend = keep,
                    toUndo = oldStrokes.filter { !it.isDayMarker }.map { it.id },
                    archiveStrokes = oldStrokes,
                    pendingIds = keep.mapTo(HashSet()) { it.id }
                )
            }
            if (newDay != null && currentDay != null && newDay < currentDay) {
                return unchanged(local)
            }
            // Marcador del mismo día: cae al caso general y se añade.
        }

        return MergeResult(strokes = (local + stroke).sortedWith(StrokeDrawOrder))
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
        now: Long,
        deletedIds: Set<String> = emptySet()
    ): MergeResult {
        // Nunca se re-añade un trazo que este dispositivo borró/deshizo/limpió,
        // aunque el fetch devuelva una vista anterior o el otro teléfono lo
        // reenvíe. Es el complemento cliente de las lápidas del servidor.
        val liveLocal = local.filter { it.id !in deletedIds }
        val liveRemote = remote.filter { it.id !in deletedIds }
        val remoteIds = liveRemote.mapTo(HashSet()) { it.id }

        if (liveRemote.isEmpty()) {
            if (!initialized) {
                // Primera vez en la sala: se comparte todo lo local.
                return MergeResult(
                    strokes = liveLocal,
                    toSend = liveLocal,
                    initialized = true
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
                pendingIds = retained
            )
        }

        // Se conservan/reenvían solo los trazos PROPIOS aún sin confirmar
        // (pendingUploads). No se reenvían "recientes" ajenos: si el otro
        // teléfono los deshizo, reenviarlos los resucitaría (el upsert quita
        // la lápida). Esto elimina el `createdAt > cutoff` anterior.
        val pending = liveLocal.filter {
            it.id !in remoteIds &&
                it.id in pendingIds &&
                it.id != pendingDayResetMarkerId
        }
        val merged = (liveRemote + pending).sortedWith(StrokeDrawOrder)
        return MergeResult(
            strokes = merged,
            toSend = pending,
            initialized = true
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
