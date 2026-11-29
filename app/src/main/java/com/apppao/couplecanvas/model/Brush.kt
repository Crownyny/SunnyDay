package com.apppao.couplecanvas.model

/** Extremo de un trazo (independiente de Compose y de android.graphics). */
enum class Cap { Round, Square, Butt }

/** Unión entre los segmentos de un trazo. */
enum class Join { Round, Bevel, Miter }

/**
 * Una pasada del pincel: una capa de trazo con su ancho, opacidad y guiones.
 * Un pincel puede pintar varias pasadas superpuestas (por ejemplo, el neón
 * pinta un halo ancho y translúcido debajo del trazo principal).
 */
data class BrushPass(
    val widthScale: Float = 1f,
    val alphaScale: Float = 1f,
    /** Largo del guion en unidades de ancho del trazo; 0 = trazo continuo. */
    val dashOn: Float = 0f,
    val dashOff: Float = 0f
)

/**
 * Especificación pura de un pincel: describe cómo se pintan sus pasadas sin
 * depender de Compose ni de android.graphics. Cada capa (vista previa en
 * Compose y rasterizado a bitmap) traduce esta especificación a su propio
 * sistema de dibujo, de modo que el aspecto de un pincel se define una sola vez.
 */
data class BrushSpec(
    val cap: Cap = Cap.Round,
    val join: Join = Join.Round,
    val passes: List<BrushPass> = listOf(BrushPass())
) {
    /** Multiplicador de ancho máximo: define cuánto sobresale el trazo de su eje. */
    val maxWidthScale: Float get() = passes.maxOfOrNull { it.widthScale } ?: 1f
}

/** Pinceles disponibles. Su clave se guarda en `Stroke.brush`. */
enum class BrushType(val key: String, val label: String, val spec: BrushSpec) {
    Pen("pen", "Bolígrafo", BrushSpec()),
    Pencil("pencil", "Lápiz", BrushSpec(passes = listOf(BrushPass(widthScale = 0.6f)))),
    Marker(
        "marker",
        "Marcador",
        BrushSpec(cap = Cap.Butt, join = Join.Bevel, passes = listOf(BrushPass(widthScale = 1.6f, alphaScale = 0.9f)))
    ),
    Highlighter(
        "highlighter",
        "Resaltador",
        BrushSpec(cap = Cap.Butt, passes = listOf(BrushPass(widthScale = 3f, alphaScale = 0.4f)))
    ),
    Dashed("dashed", "Punteado", BrushSpec(passes = listOf(BrushPass(dashOn = 2f, dashOff = 1.5f)))),
    Neon(
        "neon",
        "Neón",
        BrushSpec(
            passes = listOf(
                BrushPass(widthScale = 3f, alphaScale = 0.12f),
                BrushPass(widthScale = 1.8f, alphaScale = 0.25f),
                BrushPass(widthScale = 1f, alphaScale = 1f)
            )
        )
    );

    companion object {
        fun fromKey(key: String?): BrushType = entries.firstOrNull { it.key == key } ?: Pen
    }
}
