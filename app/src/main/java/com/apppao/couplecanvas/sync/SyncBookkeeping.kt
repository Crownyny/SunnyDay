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
 *
 * Centraliza la invariante «mutar + persistir» y es independiente de Android.
 * No conoce el dibujo ni las RPC: solo el estado y su persistencia.
 */
class SyncBookkeeping(private val store: PrefsStore) {

    private var room: String? = null
    private val pending = mutableSetOf<String>()
    private val deleted = mutableSetOf<String>()

    /** Solo lectura para pasarlos al [MergeEngine]. */
    val pendingIds: Set<String> get() = pending
    val deletedIds: Set<String> get() = deleted

    fun isPending(id: String): Boolean = id in pending

    private fun pendingKey(r: String) = "pending_strokes_$r"
    private fun dayKey(r: String) = "pending_day_reset_$r"

    /** Carga el estado persistido de una sala (y limpia el anterior). */
    fun load(newRoom: String?) {
        room = newRoom
        pending.clear()
        deleted.clear()
        val r = newRoom?.takeIf { it.isNotBlank() } ?: return
        pending += store.getStringSet(pendingKey(r))
        deleted += store.getStringSet(DELETED_KEY)
    }

    private fun savePending() {
        val r = room?.takeIf { it.isNotBlank() } ?: return
        store.putStringSet(pendingKey(r), pending.toSet())
    }

    private fun saveDeleted() {
        store.putStringSet(DELETED_KEY, deleted.toSet())
    }

    // ── Pendientes ──────────────────────────────────────────────────────────
    fun markPending(id: String) {
        if (room == null) return
        if (pending.add(id)) savePending()
    }

    fun clearPending(id: String) {
        if (pending.remove(id)) savePending()
    }

    fun clearAllPending() {
        if (pending.isEmpty()) return
        pending.clear()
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
        if (deleted.remove(id)) saveDeleted()
    }

    fun clearDeleted() {
        if (deleted.isEmpty()) return
        deleted.clear()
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
    }
}
