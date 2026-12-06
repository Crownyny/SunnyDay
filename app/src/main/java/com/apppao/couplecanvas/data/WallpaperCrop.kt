package com.apppao.couplecanvas.data

import android.content.Context

/**
 * Composición del fondo de pantalla.
 *
 * Se dibuja el **contenido completo** del dibujo (igual que la vista del inicio)
 * y se transforma libremente dentro de la pantalla:
 *
 * - [scale]: 1 = todo el dibujo encaja; mayor acerca, menor aleja.
 * - [offsetX] / [offsetY]: desplazamiento como fracción del ancho/alto de la
 *   pantalla (0 = centrado).
 */
data class WallpaperCrop(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    fun safe(): WallpaperCrop = copy(
        scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
        offsetX = offsetX.coerceIn(-OFFSET_LIMIT, OFFSET_LIMIT),
        offsetY = offsetY.coerceIn(-OFFSET_LIMIT, OFFSET_LIMIT)
    )

    companion object {
        const val MIN_SCALE = 0.4f
        const val MAX_SCALE = 4f
        private const val OFFSET_LIMIT = 2f

        private const val PREFS = "pao_preferences"
        private const val KEY_SET = "wallpaper_crop_set"
        private const val KEY_SCALE = "wallpaper_scale"
        private const val KEY_OFFSET_X = "wallpaper_offset_x"
        private const val KEY_OFFSET_Y = "wallpaper_offset_y"

        fun load(context: Context): WallpaperCrop? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_SET, false)) return null
            return WallpaperCrop(
                scale = prefs.getFloat(KEY_SCALE, 1f),
                offsetX = prefs.getFloat(KEY_OFFSET_X, 0f),
                offsetY = prefs.getFloat(KEY_OFFSET_Y, 0f)
            ).safe()
        }

        fun save(context: Context, crop: WallpaperCrop) {
            val safe = crop.safe()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SET, true)
                .putFloat(KEY_SCALE, safe.scale)
                .putFloat(KEY_OFFSET_X, safe.offsetX)
                .putFloat(KEY_OFFSET_Y, safe.offsetY)
                .apply()
        }

        fun clear(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SET)
                .remove(KEY_SCALE)
                .remove(KEY_OFFSET_X)
                .remove(KEY_OFFSET_Y)
                .apply()
        }
    }
}
