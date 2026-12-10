package com.apppao.couplecanvas.sync

/**
 * Almacén de preferencias mínimo (clave→valor) para desacoplar
 * [SyncBookkeeping] de Android y poder testearlo en JVM.
 */
interface PrefsStore {
    fun getStringSet(key: String): Set<String>
    fun putStringSet(key: String, value: Set<String>)
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/**
 * Estado de sincronización de bajo nivel, extraído de `PaoViewModel`:
 * - `pending`: ids de trazos propios aún sin confirmar por el servidor.
 * - `deleted`: ids que este teléfono borró/deshizo/limpió (tombstones locales).
 * - `generation`: versión del último `markPending` de cada id. Un callback de
 *   subida solo puede limpiar el pendiente si nadie lo volvió a marcar (redo)
 *   después de enviarlo.
 *
 * Centraliza la invariante «mutar + persistir» y es independiente de Android.
 * No conoce el dibujo ni las RPC: solo el estado y su persistencia.
 */
class SyncBookkeeping(private val store: PrefsStore) {

    private var room: String? = null
    private val pending = mutableSetOf<String>()

    // Lápidas de hoy y de ayer: la unión sigue protegiendo en la ventana del
    // cambio de día, pero el conjunto queda acotado (~2 días de actividad).
    private val deleted = mutableSetOf<String>()
    private val deletedPrevious = mutableSetOf<String>()

    private val pendingGeneration = mutableMapOf<String, Long>()
    private var generationCounter = 0L

    /** Solo lectura para pasarlos al [MergeEngine]. */
    val pendingIds: Set<String> get() = pending

    val deletedIds: Set<String>
        get() = if (deletedPrevious.isEmpty()) deleted else deleted + deletedPrevious

    fun isPending(id: String): Boolean = id in pending

    /** Generación actual del pendiente, o `null` si no está pendiente. */
    fun generationOf(id: String): Long? = pendingGeneration[id]

    private fun pendingKey(r: String) = "pending_strokes_$r"
    private fun dayKey(r: String) = "pending_day_reset_$r"

    private fun isIsoDay(value: String?): Boolean = value != null && ISO_DAY.matches(value)

    /** Carga el estado persistido de una sala (y limpia el anterior). */
    fun load(newRoom: String?) {
        room = newRoom
        pending.clear()
        pendingGeneration.clear()
        deleted.clear()
        deletedPrevious.clear()
        val r = newRoom?.takeIf { it.isNotBlank() } ?: return
        pending += store.getStringSet(pendingKey(r))
        deleted += store.getStringSet(DELETED_KEY)
        deletedPrevious += store.getStringSet(DELETED_PREV_KEY)
    }

    private fun savePending() {
        val r = room?.takeIf { it.isNotBlank() } ?: return
        // Las generaciones de ids que ya no están pendientes no se conservan.
        pendingGeneration.keys.retainAll(pending)
        store.putStringSet(pendingKey(r), pending.toSet())
    }

    private fun saveDeleted() {
        store.putStringSet(DELETED_KEY, deleted.toSet())
        store.putStringSet(DELETED_PREV_KEY, deletedPrevious.toSet())
    }

    // ── Pendientes ──────────────────────────────────────────────────────────
    /**
     * Marca [id] como pendiente y devuelve su token de generación. El callback
     * de la subida debe usar [clearPendingIfCurrent] con ese token para no
     * borrar un pendiente que un redo volvió a crear entretanto.
     */
    fun markPending(id: String): Long {
        if (room == null) return 0L
        generationCounter += 1
        pendingGeneration[id] = generationCounter
        if (pending.add(id)) savePending()
        return generationCounter
    }

    fun clearPending(id: String) {
        pendingGeneration.remove(id)
        if (pending.remove(id)) savePending()
    }

    /**
     * Borra el pendiente solo si sigue siendo la misma generación que cuando se
     * envió. Si el id no tiene generación registrada (pendiente cargado de
     * prefs o añadido por el merge), se limpia: no hay ningún redo que proteger.
     */
    fun clearPendingIfCurrent(id: String, token: Long): Boolean {
        val current = pendingGeneration[id]
        if (current != null && current != token) return false
        pendingGeneration.remove(id)
        if (pending.remove(id)) savePending()
        return true
    }

    fun clearAllPending() {
        if (pending.isEmpty() && pendingGeneration.isEmpty()) return
        pending.clear()
        pendingGeneration.clear()
        savePending()
    }

    fun retainPending(ids: Set<String>) {
        if (pending.retainAll(ids)) savePending()
    }

    fun removePending(ids: Collection<String>): Boolean {
        val changed = pending.removeAll(ids.toSet())
        if (changed) savePending()
        return changed
    }

    fun replacePending(ids: Set<String>?) {
        if (ids == null || ids == pending) return
        pending.clear()
        pending += ids
        savePending()
    }

    // ── Borrados (tombstones locales) ───────────────────────────────────────
    fun markDeleted(ids: Collection<String>) {
        if (ids.isNotEmpty() && deleted.addAll(ids)) saveDeleted()
    }

    fun unmarkDeleted(id: String) {
        val removedCurrent = deleted.remove(id)
        val removedPrevious = deletedPrevious.remove(id)
        if (removedCurrent || removedPrevious) saveDeleted()
    }

    /** Quita varias lápidas a la vez (p. ej. las del día que se archiva). */
    fun unmarkDeleted(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        val removedCurrent = deleted.removeAll(set)
        val removedPrevious = deletedPrevious.removeAll(set)
        if (removedCurrent || removedPrevious) saveDeleted()
    }

    /**
     * Rota las lápidas como máximo una vez por día: las de hoy pasan a «ayer»
     * y las de anteayer se descartan, acotando el conjunto sin perder la
     * protección durante la ventana del cambio de día.
     *
     * La marca de rotación es GLOBAL (como los propios conjuntos, que son ids
     * UUID): si fuera por sala, cambiar de sala el mismo día volvería a rotar y
     * descartaría «ayer» antes de tiempo. Tampoco rota si el reloj retrocede.
     */
    fun rotateDeletedIfNeeded(today: String) {
        if (room.isNullOrBlank()) return
        val last = store.getString(DELETED_ROTATION_DAY)
        if (isIsoDay(today) && last != null && isIsoDay(last) && today <= last) return
        deletedPrevious.clear()
        deletedPrevious += deleted
        deleted.clear()
        store.putString(DELETED_ROTATION_DAY, today)
        saveDeleted()
    }

    fun clearDeleted() {
        if (deleted.isEmpty() && deletedPrevious.isEmpty()) return
        deleted.clear()
        deletedPrevious.clear()
        saveDeleted()
    }

    // ── Marcador de reinicio diario pendiente ───────────────────────────────
    fun pendingDayResetMarkerId(): String? =
        room?.takeIf { it.isNotBlank() }?.let { store.getString(dayKey(it)) }

    fun setPendingDayResetMarker(id: String) {
        room?.takeIf { it.isNotBlank() }?.let { store.putString(dayKey(it), id) }
    }

    fun clearPendingDayResetMarker() {
        room?.takeIf { it.isNotBlank() }?.let { store.remove(dayKey(it)) }
    }

    private companion object {
        const val DELETED_KEY = "deleted_stroke_ids"
        const val DELETED_PREV_KEY = "deleted_stroke_ids_prev"
        const val DELETED_ROTATION_DAY = "deleted_rotation_day"
        val ISO_DAY = Regex("\\d{4}-\\d{2}-\\d{2}")
    }
}
