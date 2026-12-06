package com.apppao.couplecanvas.ui

import kotlin.math.abs

/** Resultado de ajustar el centro de un objeto a las guías del tablero. */
internal data class CenterSnap(
    val dx: Float,
    val dy: Float,
    val guideX: Float?,
    val guideY: Float?
)

/**
 * Calcula cuánto hay que desplazar el centro (x, y) para que quede alineado con
 * el centro del tablero o con sus tercios, si está a menos de [threshold].
 *
 * Es lógica pura (sin Compose) a propósito, para poder cubrirla con tests de
 * regresión.
 */
internal fun computeCenterSnap(
    x: Float,
    y: Float,
    boardWidth: Float,
    boardHeight: Float,
    threshold: Float
): CenterSnap {
    if (boardWidth <= 0f || boardHeight <= 0f) {
        return CenterSnap(0f, 0f, null, null)
    }
    val targetX = closestBoardGuide(x, boardWidth, threshold)
    val targetY = closestBoardGuide(y, boardHeight, threshold)
    return CenterSnap(
        dx = targetX?.minus(x) ?: 0f,
        dy = targetY?.minus(y) ?: 0f,
        guideX = targetX,
        guideY = targetY
    )
}

private fun closestBoardGuide(value: Float, boardSize: Float, threshold: Float): Float? {
    val targets = floatArrayOf(boardSize / 2f, boardSize / 3f, boardSize * 2f / 3f)
    val closest = targets.minByOrNull { abs(value - it) } ?: return null
    return if (abs(value - closest) <= threshold) closest else null
}
