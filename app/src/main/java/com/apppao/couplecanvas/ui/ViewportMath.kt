package com.apppao.couplecanvas.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

/**
 * Fracciones del lienzo (0..1) que cubre el rectángulo visible del tablero.
 * Se envían a la otra persona para dibujar su encuadre.
 */
internal fun viewportFractions(
    topLeftSource: Offset,
    bottomRightSource: Offset,
    sourceWidth: Float,
    sourceHeight: Float
): Rect {
    if (sourceWidth <= 0f || sourceHeight <= 0f) return Rect(0f, 0f, 1f, 1f)
    return Rect(
        left = topLeftSource.x / sourceWidth,
        top = topLeftSource.y / sourceHeight,
        right = bottomRightSource.x / sourceWidth,
        bottom = bottomRightSource.y / sourceHeight
    )
}

/**
 * Calcula el offset y la escala del lienzo para encuadrar [sourceRect] en el
 * tablero local (usado por «centrar en la otra persona»).
 */
internal fun focusOnSourceRect(
    sourceRect: Rect,
    fitOffset: Offset,
    fitScale: Float,
    boardSize: IntSize,
    minScale: Float = 0.25f,
    maxScale: Float = 5f
): CanvasTransform {
    val boardWidth = sourceRect.width * fitScale
    val boardHeight = sourceRect.height * fitScale
    if (boardWidth <= 0f || boardHeight <= 0f) return CanvasTransform(Offset.Zero, 1f)
    val scale = min(boardSize.width / boardWidth, boardSize.height / boardHeight)
        .coerceIn(minScale, maxScale)
    val boardCenter = Offset(
        fitOffset.x + sourceRect.center.x * fitScale,
        fitOffset.y + sourceRect.center.y * fitScale
    )
    val offset = Offset(
        boardSize.width / 2f - boardCenter.x * scale,
        boardSize.height / 2f - boardCenter.y * scale
    )
    return CanvasTransform(offset, scale)
}
