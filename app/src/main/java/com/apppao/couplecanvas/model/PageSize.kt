package com.apppao.couplecanvas.model

/**
 * Espacio de página que debe usar un trazo nuevo en [drawing]: conserva el
 * tamaño ya guardado del dibujo (aunque solo tenga el marcador del día) y usa
 * el tablero actual solo si aún no hay página.
 *
 * Antes, en un lienzo sin contenido visible, el primer trazo se sellaba con la
 * página vieja (`drawing.canvasWidth`) pero el dibujo se pasaba a la página del
 * tablero, dejando ese trazo con un espacio distinto al del resto.
 */
fun Drawing.pageSizeForNewStroke(boardWidth: Int, boardHeight: Int): Pair<Int, Int> =
    if (canvasWidth > 0 && canvasHeight > 0) {
        canvasWidth to canvasHeight
    } else {
        boardWidth to boardHeight
    }
