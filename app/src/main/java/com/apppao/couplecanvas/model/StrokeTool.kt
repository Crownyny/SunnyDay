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
 * Copia apta para sincronizar. Si la imagen ya está en Storage (`imageUrl`),
 * se omite el `imageBase64` para no enviar megabytes por el canal Realtime ni
 * por las RPC. Si aún no hay URL (subida pendiente o fallida), se conserva el
 * base64 como respaldo para no perder la imagen.
 */
fun Stroke.forSync(): Stroke =
    if (imageUrl != null && imageBase64 != null) copy(imageBase64 = null) else this
