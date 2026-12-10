package com.apppao.couplecanvas.data

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isTool

/**
 * Resultado de incorporar una capa de imagen (foto de fondo o imagen encima)
 * al dibujo.
 *
 * - [drawing]: nuevo estado con la capa ya añadida.
 * - [previousBackgroundIds]: ids de las fotos de fondo que la reemplazan.
 * - [pendingIds]: ids que deben marcarse como pendientes de subir. Se calcula
 *   junto con el commit para que marcar y persistir sea atómico.
 */
data class PhotoLayerCommit(
    val drawing: Drawing,
    val previousBackgroundIds: List<String>,
    val pendingIds: Set<String>
)

/**
 * Incorpora [layer] al dibujo y devuelve, en la misma operación, el id que
 * debe quedar **pendiente** de subir.
 *
 * Bug que previene: antes el id se marcaba como pendiente solo al final, tras
 * la subida a Storage (una llamada de red de segundos). Si la app moría entre
 * el `persist()` y ese punto, la capa quedaba guardada en local pero sin
 * `pending`; en el siguiente fetch el `MergeEngine` descarta los trazos
 * locales que no están ni en el servidor ni en pendientes, y la foto se perdía.
 */
fun commitPhotoLayer(
    drawing: Drawing,
    layer: Stroke,
    asBackground: Boolean,
    canvasWidth: Int,
    canvasHeight: Int
): PhotoLayerCommit {
    val previousBackgrounds = if (asBackground) {
        drawing.strokes.filter { it.isTool(StrokeTool.Background) }
    } else {
        emptyList()
    }
    val baseStrokes = if (asBackground) {
        drawing.strokes.filterNot { it.isTool(StrokeTool.Background) }
    } else {
        drawing.strokes
    }

    return PhotoLayerCommit(
        drawing = drawing.copy(
            strokes = baseStrokes + layer,
            canvasWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else canvasWidth,
            canvasHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else canvasHeight
        ),
        previousBackgroundIds = previousBackgrounds.map { it.id },
        pendingIds = setOf(layer.id)
    )
}
