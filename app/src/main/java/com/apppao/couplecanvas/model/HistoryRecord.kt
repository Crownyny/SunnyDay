package com.apppao.couplecanvas.model

import kotlinx.serialization.Serializable

/** Un dibujo archivado de un día, compartido entre los dos teléfonos. */
@Serializable
data class HistoryRecord(
    val day: String,
    val author: String = "",
    val payload: Drawing,
    val createdAt: Long = 0L
)
