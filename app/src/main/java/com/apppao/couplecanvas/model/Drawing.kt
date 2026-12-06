package com.apppao.couplecanvas.model

import kotlinx.serialization.Serializable

@Serializable
data class DrawPoint(val x: Float, val y: Float)

@Serializable
data class Stroke(
    val id: String = "",
    val sender: String = "",
    val createdAt: Long = 0L,
    val points: List<DrawPoint> = emptyList(),
    val colorArgb: Long = 0xFF111111L,
    val width: Float = 8f,
    val eraser: Boolean = false,
    val tool: String = "brush",
    val brush: String = "pen",
    val shape: String = "rect",
    val filled: Boolean = false,
    val segments: Int = 0,
    val rotation: Float = 0f,
    val emoji: String? = null,
    val imageBase64: String? = null,
    /** URL pública en Storage; si existe, el `imageBase64` se omite al sincronizar. */
    val imageUrl: String? = null,
    val imageScale: Float = 1f,
    val imageOffsetX: Float = 0f,
    val imageOffsetY: Float = 0f,
    val dayKey: String? = null,
    /** Secuencia monotónica asignada por el servidor; 0 = aún sin asignar. */
    val seq: Long = 0L
)

@Serializable
data class Drawing(
    val strokes: List<Stroke> = emptyList(),
    val canvasWidth: Int = 0,
    val canvasHeight: Int = 0
)
