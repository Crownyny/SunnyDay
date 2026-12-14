package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import kotlinx.serialization.Serializable

enum class SyncStatus {
    Disconnected,
    Connecting,
    Connected
}

@Serializable
data class ViewportRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

@Serializable
data class SyncMessage(
    val type: String,
    val origin: String = "",
    val stroke: Stroke? = null,
    val strokeId: String? = null,
    val viewport: ViewportRect? = null,
    val name: String? = null,
    val titleStyle: String? = null,
    val subtitle: String? = null,
    val canvasWidth: Int? = null,
    val canvasHeight: Int? = null
)

/**
 * Fila devuelta por `pao_get_strokes_seq`: el trazo junto con su secuencia de
 * servidor. `seq` es el orden definitivo; `payload.seq` (si existe) se ignora
 * y se sobrescribe con el valor de la columna.
 */
@Serializable
data class SequencedStroke(
    val seq: Long = 0L,
    val payload: Stroke
)
