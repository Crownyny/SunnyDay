package com.apppao.couplecanvas.sync

import com.apppao.couplecanvas.model.Stroke
import kotlinx.serialization.Serializable

enum class SyncStatus {
    Disconnected,
    Connecting,
    Connected
}

@Serializable
data class SyncMessage(
    val type: String,
    val origin: String = "",
    val stroke: Stroke? = null,
    val strokeId: String? = null,
    val strokes: List<Stroke>? = null,
    val canvasWidth: Int = 0,
    val canvasHeight: Int = 0
)
