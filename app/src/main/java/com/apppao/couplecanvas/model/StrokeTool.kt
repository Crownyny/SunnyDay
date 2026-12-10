package com.apppao.couplecanvas.model

/**
 * Tipos de trazo reconocidos por la app.
 *
 * La clave (`key`) sigue siendo el valor serializado en `Stroke.tool` (String)
 * para **no romper** la compatibilidad con los dibujos ya guardados en local,
 * en Supabase y en el historial. El código fuente debe referirse a estos tipos
 * mediante [StrokeTool] en lugar de literales; `Stroke.tool` se conserva como
 * String solo como formato de persistencia y de red.
 *
 * Las entradas [Line], [Rect] y [Ellipse] son claves heredadas que todavía se
 * aceptan al leer dibujos antiguos (ver `DrawingRepository.shapeOf`).
 */
enum class StrokeTool(val key: String) {
    Brush("brush"),
    Shape("shape"),
    Emoji("emoji"),
    Fill("fill"),
    Eraser("eraser"),
    Background("background"),
    BackgroundColor("background_color"),
    DayMarker("day_marker"),
    Image("image"),

    // Claves heredadas (compatibilidad de lectura).
    Line("line"),
    Rect("rect"),
    Ellipse("ellipse");

    companion object {
        /** Resuelve una clave a su tipo; devuelve `null` si es desconocida. */
        fun fromKey(key: String?): StrokeTool? = entries.firstOrNull { it.key == key }
    }
}

/** Tipo de trazo resuelto, o `null` si la clave guardada es desconocida. */
val Stroke.toolType: StrokeTool?
    get() = StrokeTool.fromKey(tool)

/** `true` si el trazo es un marcador de cambio de día. */
val Stroke.isDayMarker: Boolean
    get() = tool == StrokeTool.DayMarker.key

/** `true` si el trazo dibuja contenido visible (no marcador ni color de fondo). */
val Stroke.isContent: Boolean
    get() = tool != StrokeTool.DayMarker.key && tool != StrokeTool.BackgroundColor.key

/** Compara el tipo del trazo sin depender del literal de su clave. */
fun Stroke.isTool(tool: StrokeTool): Boolean = this.tool == tool.key

/**
 * Margen (en páginas) alrededor de la página que sigue siendo dibujable y
 * renderizable. El render recorta el contenido a 2 páginas por la izquierda y
 * 3 por la derecha, así que 1,5 deja medio página de holgura para el grosor
 * del pincel.
 */
const val DRAWABLE_MARGIN_PAGES = 1.5f

/**
 * Acota el trazo al área dibujable (la página más [DRAWABLE_MARGIN_PAGES]).
 *
 * No descarta puntos: los pega al borde. Antes, los trazos que caían lejos de
 * la página quedaban fuera del bitmap rasterizado y desaparecían al soltar el
 * dedo, lo que parecía que el trazo «se borraba».
 */
fun Stroke.clampedToDrawableArea(pageWidth: Int, pageHeight: Int): Stroke {
    if (pageWidth <= 0 || pageHeight <= 0 || points.isEmpty()) return this

    val minX = -DRAWABLE_MARGIN_PAGES * pageWidth
    val maxX = (1f + DRAWABLE_MARGIN_PAGES) * pageWidth
    val minY = -DRAWABLE_MARGIN_PAGES * pageHeight
    val maxY = (1f + DRAWABLE_MARGIN_PAGES) * pageHeight
    return copy(
        points = points.map { point ->
            DrawPoint(
                x = point.x.coerceIn(minX, maxX),
                y = point.y.coerceIn(minY, maxY)
            )
        }
    )
}

/**
 * Copia apta para sincronizar. Si la imagen ya está en Storage (`imageUrl`),
 * se omite el `imageBase64` para no enviar megabytes por el canal Realtime ni
 * por las RPC. Si aún no hay URL (subida pendiente o fallida), se conserva el
 * base64 como respaldo para no perder la imagen.
 */
fun Stroke.forSync(): Stroke =
    if (imageUrl != null && imageBase64 != null) copy(imageBase64 = null) else this
