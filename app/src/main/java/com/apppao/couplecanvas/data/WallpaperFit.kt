package com.apppao.couplecanvas.data

/** Rectángulo en píxeles (left, top, right, bottom). */
data class FitRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Rectángulos de salida para el modo «dibujo completo»:
 *
 * - **cover**: el dibujo escalado para llenar toda la pantalla (fondo difuminado).
 * - **contain**: el dibujo completo, escalado para caber entero y centrado.
 *
 * Ambos conservan la proporción de la imagen. Son píxeles de salida.
 */
fun fitAllRects(
    imageWidth: Int,
    imageHeight: Int,
    outputWidth: Int,
    outputHeight: Int
): Pair<FitRect, FitRect> {
    val iw = imageWidth.coerceAtLeast(1).toFloat()
    val ih = imageHeight.coerceAtLeast(1).toFloat()
    val ow = outputWidth.coerceAtLeast(1).toFloat()
    val oh = outputHeight.coerceAtLeast(1).toFloat()

    val coverScale = maxOf(ow / iw, oh / ih)
    val coverWidth = iw * coverScale
    val coverHeight = ih * coverScale
    val coverLeft = (ow - coverWidth) / 2f
    val coverTop = (oh - coverHeight) / 2f

    val containScale = minOf(ow / iw, oh / ih)
    val containWidth = iw * containScale
    val containHeight = ih * containScale
    val containLeft = (ow - containWidth) / 2f
    val containTop = (oh - containHeight) / 2f

    return FitRect(
        coverLeft,
        coverTop,
        coverLeft + coverWidth,
        coverTop + coverHeight
    ) to FitRect(
        containLeft,
        containTop,
        containLeft + containWidth,
        containTop + containHeight
    )
}
