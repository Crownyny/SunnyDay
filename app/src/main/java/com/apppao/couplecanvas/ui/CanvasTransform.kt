package com.apppao.couplecanvas.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize

/** Transformación del lienzo: nuevo desplazamiento y escala. */
internal data class CanvasTransform(
    val offset: Offset,
    val scale: Float
)

/**
 * Calcula el nuevo offset y escala del lienzo al hacer zoom/paneo.
 *
 * [centroid] es el pivote del zoom en píxeles de pantalla; [pan] es el
 * desplazamiento de los dedos y [zoom] el factor relativo. Se extrae como
 * función pura para poder cubrirla con tests.
 */
internal fun applyPanZoom(
    viewOffset: Offset,
    viewScale: Float,
    centroid: Offset,
    pan: Offset,
    zoom: Float,
    minScale: Float = 0.25f,
    maxScale: Float = 5f
): CanvasTransform {
    val newScale = (viewScale * zoom).coerceIn(minScale, maxScale)
    val factor = newScale / viewScale
    return CanvasTransform(
        offset = centroid - (centroid - viewOffset) * factor + pan,
        scale = newScale
    )
}

/**
 * Factor de zoom relativo entre dos "spans" de dedos. Con un solo dedo (o sin
 * span válido) devuelve 1 para que el paneo siga funcionando.
 */
internal fun relativeZoom(previousSpan: Float, currentSpan: Float): Float =
    if (previousSpan > 0f && currentSpan > 0f) {
        (currentSpan / previousSpan).coerceIn(0.5f, 2f)
    } else {
        1f
    }

/**
 * Solo se aplica zoom/paneo cuando el número de dedos no cambia.
 *
 * Al añadir o quitar un dedo, el centroide salta de un dedo al punto medio (o al
 * revés); si se aplicara ese salto como paneo, la vista se movería sola.
 */
internal fun shouldApplyPanZoom(previousCount: Int, currentCount: Int): Boolean =
    previousCount > 0 && previousCount == currentCount

/**
 * Reescala un rectángulo (en píxeles del tablero) cuando el tablero cambia de
 * tamaño, para que el objeto conserve su posición y tamaño relativos.
 *
 * Es lo que evita que un emoji colocado salte al ocultarse la barra inferior.
 */
internal fun scaleRectToCanvas(rect: Rect, previous: IntSize, current: IntSize): Rect {
    if (previous.width <= 0 || previous.height <= 0) return rect
    val sx = current.width / previous.width.toFloat()
    val sy = current.height / previous.height.toFloat()
    return Rect(
        left = rect.left * sx,
        top = rect.top * sy,
        right = rect.right * sx,
        bottom = rect.bottom * sy
    )
}
