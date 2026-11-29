package com.apppao.couplecanvas.model

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 2π */
private const val TAU = 6.2831855f

/** Media vuelta (π). */
private const val HALF_PI = 1.5707964f

/**
 * Formas geométricas disponibles. La geometría se calcula a partir de los dos
 * puntos de ancla del arrastre (esquina a esquina) y, para polígono y estrella,
 * del número de lados/puntas. No depende de Compose ni de android.graphics:
 * devuelve vértices como [DrawPoint], de modo que la vista previa, el rasterizado
 * y las miniaturas comparten exactamente la misma forma.
 */
enum class ShapeType(
    val key: String,
    val label: String,
    /** Si el contorno es cerrado (admite relleno). */
    val closed: Boolean,
    /** Si usa el parámetro de lados/puntas. */
    val needsSegments: Boolean
) {
    Line("line", "Línea", closed = false, needsSegments = false),
    Rect("rect", "Rect", closed = true, needsSegments = false),
    RoundedRect("rrect", "Redond.", closed = true, needsSegments = false),
    Ellipse("ellipse", "Círculo", closed = true, needsSegments = false),
    Triangle("triangle", "Triáng.", closed = true, needsSegments = false),
    Rhombus("rhombus", "Rombo", closed = true, needsSegments = false),
    Arrow("arrow", "Flecha", closed = false, needsSegments = false),
    Polygon("polygon", "Polígono", closed = true, needsSegments = true),
    Star("star", "Estrella", closed = true, needsSegments = true),
    Heart("heart", "Corazón", closed = true, needsSegments = false),
    Crescent("crescent", "Luna", closed = true, needsSegments = false);

    companion object {
        fun fromKey(key: String?): ShapeType? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Vértices del contorno de la forma, inscrita en la caja definida por [a] y [b]
 * (en cualquier orden). [segments] solo aplica a polígono y estrella.
 */
fun ShapeType.outline(a: DrawPoint, b: DrawPoint, segments: Int): List<DrawPoint> {
    val left = minOf(a.x, b.x)
    val top = minOf(a.y, b.y)
    val right = maxOf(a.x, b.x)
    val bottom = maxOf(a.y, b.y)
    val width = right - left
    val height = bottom - top
    val cx = (left + right) / 2f
    val cy = (top + bottom) / 2f

    return when (this) {
        ShapeType.Line -> listOf(a, b)

        ShapeType.Rect -> listOf(
            DrawPoint(left, top),
            DrawPoint(right, top),
            DrawPoint(right, bottom),
            DrawPoint(left, bottom)
        )

        ShapeType.RoundedRect ->
            roundedRect(left, top, right, bottom, minOf(width, height) * 0.2f)

        ShapeType.Ellipse -> ellipse(cx, cy, width / 2f, height / 2f, 48)

        ShapeType.Triangle -> listOf(
            DrawPoint(cx, top),
            DrawPoint(right, bottom),
            DrawPoint(left, bottom)
        )

        ShapeType.Rhombus -> listOf(
            DrawPoint(cx, top),
            DrawPoint(right, cy),
            DrawPoint(cx, bottom),
            DrawPoint(left, cy)
        )

        ShapeType.Arrow -> arrow(a, b)

        ShapeType.Polygon -> {
            val sides = segments.coerceIn(3, 12)
            regularPolygon(cx, cy, minOf(width, height) / 2f, sides)
        }

        ShapeType.Star -> {
            val points = segments.coerceIn(3, 12)
            star(cx, cy, minOf(width, height) / 2f, points)
        }

        ShapeType.Heart -> heart(cx, cy, width, height)

        ShapeType.Crescent -> crescent(left, top, right, bottom)
    }
}

private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int): List<DrawPoint> =
    List(n) { i ->
        val angle = TAU * i / n
        DrawPoint(cx + rx * cos(angle), cy + ry * sin(angle))
    }

private fun regularPolygon(cx: Float, cy: Float, radius: Float, sides: Int): List<DrawPoint> =
    List(sides) { i ->
        val angle = -HALF_PI + TAU * i / sides
        DrawPoint(cx + radius * cos(angle), cy + radius * sin(angle))
    }

private fun star(cx: Float, cy: Float, outerRadius: Float, points: Int): List<DrawPoint> {
    val innerRadius = outerRadius * 0.45f
    return List(points * 2) { i ->
        val angle = -HALF_PI + Math.PI * i / points
        val radius = if (i % 2 == 0) outerRadius else innerRadius
        DrawPoint(cx + radius * cos(angle.toFloat()), cy + radius * sin(angle.toFloat()))
    }
}

private fun roundedRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float
): List<DrawPoint> {
    val result = ArrayList<DrawPoint>(32)
    // (centroX, centroY, ánguloInicial, ánguloFinal) por esquina, en el orden
    // superior-derecha, inferior-derecha, inferior-izquierda, superior-izquierda.
    val corners = listOf(
        floatArrayOf(right - radius, top + radius, -HALF_PI, 0f),
        floatArrayOf(right - radius, bottom - radius, 0f, HALF_PI),
        floatArrayOf(left + radius, bottom - radius, HALF_PI, Math.PI.toFloat()),
        floatArrayOf(left + radius, top + radius, Math.PI.toFloat(), Math.PI.toFloat() + HALF_PI)
    )
    val steps = 7
    for (corner in corners) {
        val cornerX = corner[0]
        val cornerY = corner[1]
        val start = corner[2]
        val end = corner[3]
        for (i in 0..steps) {
            val angle = start + (end - start) * i / steps
            result.add(
                DrawPoint(cornerX + radius * cos(angle), cornerY + radius * sin(angle))
            )
        }
    }
    return result
}

private fun arrow(a: DrawPoint, b: DrawPoint): List<DrawPoint> {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val length = sqrt(dx * dx + dy * dy)
    if (length < 0.5f) return listOf(a, b)

    val ux = dx / length
    val uy = dy / length
    val px = -uy
    val py = ux
    val headLength = length * 0.25f
    val headHalf = headLength * 0.4f
    val baseX = b.x - ux * headLength
    val baseY = b.y - uy * headLength

    return listOf(
        a,
        DrawPoint(baseX, baseY),
        DrawPoint(baseX - px * headHalf, baseY - py * headHalf),
        b,
        DrawPoint(baseX + px * headHalf, baseY + py * headHalf)
    )
}

private fun heart(cx: Float, cy: Float, width: Float, height: Float): List<DrawPoint> {
    val n = 64
    val result = ArrayList<DrawPoint>(n)
    for (i in 0 until n) {
        val t = TAU * i / n
        val sinT = sin(t)
        val x = sinT * sinT * sinT
        val y = 13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)
        result.add(
            DrawPoint(
                cx + x * (width / 2f),
                cy - (y + 6f) * (height / 22f)
            )
        )
    }
    return result
}

/**
 * Media luna: dos arcos que comparten los extremos (los "cuernos") y abultan
 * hacia la izquierda con distinta curvatura. El arco exterior llega al borde
 * izquierdo; el interior deja un grosor de ~40 % del ancho.
 */
private fun crescent(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float
): List<DrawPoint> {
    val cy = (top + bottom) / 2f
    val width = right - left
    val a = DrawPoint(right, top)
    val b = DrawPoint(right, bottom)
    val outer = quadBezier(a, DrawPoint(left - width, cy), b, 40)
    val inner = quadBezier(b, DrawPoint(left - width * 0.2f, cy), a, 40)
    return outer + inner.subList(1, inner.size - 1)
}

/** Puntos de una curva de Bézier cuadrática, incluidos ambos extremos. */
private fun quadBezier(
    p0: DrawPoint,
    control: DrawPoint,
    p1: DrawPoint,
    samples: Int
): List<DrawPoint> {
    val result = ArrayList<DrawPoint>(samples + 1)
    for (i in 0..samples) {
        val t = i.toFloat() / samples
        val mt = 1f - t
        result.add(
            DrawPoint(
                mt * mt * p0.x + 2f * mt * t * control.x + t * t * p1.x,
                mt * mt * p0.y + 2f * mt * t * control.y + t * t * p1.y
            )
        )
    }
    return result
}
