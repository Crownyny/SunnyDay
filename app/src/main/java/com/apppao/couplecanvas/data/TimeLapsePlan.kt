package com.apppao.couplecanvas.data

import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isDayMarker
import com.apppao.couplecanvas.model.isTool

/**
 * Parámetros del vídeo time-lapse. La cadencia es fija por trazo (predecible):
 * cada trazo animado se mantiene [holdFramesPerStroke] frames y, al final, el
 * dibujo completo se muestra [finalHoldFrames] frames adicionales.
 */
data class TimeLapseConfig(
    val fps: Int = 30,
    val holdFramesPerStroke: Int = 12,
    val finalHoldFrames: Int = 45
)

/** Un tramo del vídeo: muestra los primeros [strokeCount] trazos animados. */
data class TimeLapseStep(
    val strokeCount: Int,
    val frames: Int
)

/**
 * Plan completo del time-lapse, con los trazos ya separados (base vs animados)
 * y ordenados. El orden de reproducción lo marca [Stroke.createdAt] y, si dos
 * trazos comparten instante, se desempata con [Stroke.seq].
 */
data class TimeLapseModel(
    val base: List<Stroke>,
    val animated: List<Stroke>,
    val steps: List<TimeLapseStep>,
    val fps: Int,
    val totalFrames: Int
) {
    /** Dibujo que se debe renderizar en un tramo: base + prefijo de animados. */
    fun drawingAt(source: Drawing, strokeCount: Int): Drawing =
        source.copy(strokes = base + animated.take(strokeCount))
}

/**
 * Expansión plana de los frames que debe publicar el codificador: una entrada
 * por frame, con el `strokeCount` que se renderiza en ese frame. Se separa del
 * encoder (dependiente de hardware) para poder probar el conteo en un test
 * unitario: un bug histórico publicaba una sola vez por tramo en vez de
 * `step.frames`, y el vídeo salía con 1 frame por trazo en lugar de la pausa.
 */
fun TimeLapseModel.expandedFrames(): List<Int> =
    steps.flatMap { step -> List(step.frames) { step.strokeCount } }

/**
 * Separa los trazos «base» (fondo, color de fondo y marcador de día, que se
 * muestran desde el primer frame) de los «animados» (el resto), que se
 * reproducen trazo a trazo.
 */
fun buildTimeLapseModel(drawing: Drawing, config: TimeLapseConfig): TimeLapseModel {
    val base = drawing.strokes.filter { it.isBaseStroke() }
    val animated = drawing.strokes
        .filter { !it.isBaseStroke() }
        .sortedWith(compareBy({ it.createdAt }, { it.seq }))

    val steps = buildList {
        animated.forEachIndexed { index, _ ->
            add(TimeLapseStep(strokeCount = index + 1, frames = config.holdFramesPerStroke))
        }
        // El dibujo completo se mantiene unos instantes al final.
        add(TimeLapseStep(strokeCount = animated.size, frames = config.finalHoldFrames))
    }

    val totalFrames = steps.sumOf { it.frames }
    return TimeLapseModel(base, animated, steps, config.fps, totalFrames)
}

/** Trazos que se muestran desde el primer frame (no se animan). */
private fun Stroke.isBaseStroke(): Boolean =
    isTool(StrokeTool.Background) ||
        isTool(StrokeTool.BackgroundColor) ||
        isDayMarker
