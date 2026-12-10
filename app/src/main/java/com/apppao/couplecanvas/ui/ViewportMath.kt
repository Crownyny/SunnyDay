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
 * Ancho del tablero de proporción fija (3:4 por defecto) que cabe en un área.
 *
 * El tablero se dibuja como una hoja sobre el fondo de la app: lo que queda
 * fuera de este rectángulo no es trazable y se pinta con [CanvasDesk] para que
 * no se confunda con el lienzo.
 */
internal fun boardWidthIn(
    areaWidth: Float,
    areaHeight: Float,
    aspectRatio: Float = 3f / 4f
): Float {
    if (areaWidth <= 0f || areaHeight <= 0f || aspectRatio <= 0f) return 0f
    return min(areaWidth, areaHeight * aspectRatio)
}

/**
 * Acota el desplazamiento de la vista para que el rectángulo visible del
 * tablero quede dentro de [safe] (coordenadas de origen).
 *
 * Mantener la vista dentro del área segura evita poder dibujar en zonas que el
 * render recortaría al rasterizar: eran las zonas donde el trazo «se borraba».
 */
internal fun clampViewToSafeArea(
    viewOffset: Offset,
    viewScale: Float,
    fitOffset: Offset,
    fitScale: Float,
    boardWidth: Float,
    boardHeight: Float,
    safe: Rect
): Offset {
    if (viewScale <= 0f || fitScale <= 0f || boardWidth <= 0f || boardHeight <= 0f) {
        return viewOffset
    }

    fun axis(offset: Float, boardSize: Float, fit: Float, min: Float, max: Float): Float {
        // viewOffset = board - (fit + source * fitScale) * viewScale
        val maxOffset = -(fit + min * fitScale) * viewScale
        val minOffset = boardSize - (fit + max * fitScale) * viewScale
        return if (minOffset > maxOffset) {
            // La vista es más grande que el área segura: se centra.
            boardSize / 2f - (fit + (min + max) / 2f * fitScale) * viewScale
        } else {
            offset.coerceIn(minOffset, maxOffset)
        }
    }

    return Offset(
        axis(viewOffset.x, boardWidth, fitOffset.x, safe.left, safe.right),
        axis(viewOffset.y, boardHeight, fitOffset.y, safe.top, safe.bottom)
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
