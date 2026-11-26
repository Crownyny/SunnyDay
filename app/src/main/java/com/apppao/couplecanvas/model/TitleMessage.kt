package com.apppao.couplecanvas.model

import kotlinx.serialization.Serializable

@Serializable
data class TitleMessage(
    val id: String,
    val author: String,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long
)
