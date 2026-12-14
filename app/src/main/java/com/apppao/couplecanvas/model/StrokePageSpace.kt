package com.apppao.couplecanvas.model

import kotlin.math.min

/** `true` si el trazo ya declara el espacio de página en el que se dibujó. */
val Stroke.hasSourcePage: Boolean
    get() = sourceWidth > 0 && sourceHeight > 0

/**
 * Cambia el espacio de página de un trazo al de [pageWidth] × [pageHeight].
 *
 * Los puntos, el grosor y los desplazamientos de imagen se escalan para que el
 * trazo ocupe la misma fracción de la página en tableros de distinto tamaño. La
 * página destino debe tener la misma proporción que la de origen (3:4); el
 * grosor usa la media de ambos factores para no deformarse si no coincide.
 *
 * Los trazos sin [Stroke.sourceWidth]/[Stroke.sourceHeight] (datos anteriores a
 * este campo) se devuelven sin tocar: ya se interpretan en la página del
 * dibujo. La función es idempotente.
 */
fun Stroke.withPageSpace(pageWidth: Int, pageHeight: Int): Stroke {
    if (!hasSourcePage) return this
    if (pageWidth <= 0 || pageHeight <= 0) return this
    if (sourceWidth == pageWidth && sourceHeight == pageHeight) return this

    val scaleX = pageWidth.toFloat() / sourceWidth
    val scaleY = pageHeight.toFloat() / sourceHeight
    return copy(
        points = points.map { DrawPoint(it.x * scaleX, it.y * scaleY) },
        width = width * ((scaleX + scaleY) / 2f),
        imageOffsetX = imageOffsetX * scaleX,
        imageOffsetY = imageOffsetY * scaleY,
        sourceWidth = pageWidth,
        sourceHeight = pageHeight
    )
}

/**
 * Marca con la página del par un trazo antiguo recibido de la otra persona.
 *
 * Antes de existir [Stroke.sourceWidth] el servidor solo guardaba coordenadas
 * absolutas. Como no se sabe en qué teléfono se dibujó cada una, se asume el
 * tamaño de página que la pareja anuncia al conectar; es la mejor aproximación
 * y corrige el recorte en el teléfono con el tablero más pequeño. Los trazos
 * propios y los que ya traen su página no se modifican.
 */
fun Stroke.withPeerPageIfLegacy(
    localPeerId: String,
    peerPageWidth: Int,
    peerPageHeight: Int
): Stroke {
    if (peerPageWidth <= 0 || peerPageHeight <= 0) return this
    if (hasSourcePage) return this
    if (sender.isBlank() || sender == localPeerId) return this
    return copy(sourceWidth = peerPageWidth, sourceHeight = peerPageHeight)
}

/**
 * Pasa un grosor medido en píxeles de pantalla al espacio de página.
 *
 * [pageWidth] × [pageHeight] describe el espacio de coordenadas del dibujo y
 * [boardWidth] × [boardHeight] el tamaño en pantalla al que se ajusta. Si algún
 * tamaño no es válido, devuelve [width] sin cambios.
 */
fun widthInPageSpace(
    width: Float,
    pageWidth: Int,
    pageHeight: Int,
    boardWidth: Int,
    boardHeight: Int
): Float {
    if (pageWidth <= 0 || pageHeight <= 0 || boardWidth <= 0 || boardHeight <= 0) {
        return width
    }
    val fitScale = min(
        boardWidth.toFloat() / pageWidth,
        boardHeight.toFloat() / pageHeight
    )
    return if (fitScale > 0f) width / fitScale else width
}
