package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.RectF

/**
 * Zona del tablero que se usa como fondo de pantalla.
 *
 * [centerX] y [centerY] son fracciones (0..1) del tablero y [zoom] acerca el
 * recorte. El recorte siempre conserva la proporción de la pantalla del
 * teléfono para que no queden barras.
 */
data class WallpaperCrop(
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f
) {
    fun safe(): WallpaperCrop = copy(
        zoom = zoom.coerceIn(1f, 6f),
        centerX = centerX.coerceIn(0f, 1f),
        centerY = centerY.coerceIn(0f, 1f)
    )

    companion object {
        private const val PREFS = "pao_preferences"
        private const val KEY_SET = "wallpaper_crop_set"
        private const val KEY_ZOOM = "wallpaper_crop_zoom"
        private const val KEY_CX = "wallpaper_crop_cx"
        private const val KEY_CY = "wallpaper_crop_cy"

        fun load(context: Context): WallpaperCrop? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_SET, false)) return null
            return WallpaperCrop(
                zoom = prefs.getFloat(KEY_ZOOM, 1f),
                centerX = prefs.getFloat(KEY_CX, 0.5f),
                centerY = prefs.getFloat(KEY_CY, 0.5f)
            ).safe()
        }

        fun save(context: Context, crop: WallpaperCrop) {
            val safe = crop.safe()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SET, true)
                .putFloat(KEY_ZOOM, safe.zoom)
                .putFloat(KEY_CX, safe.centerX)
                .putFloat(KEY_CY, safe.centerY)
                .apply()
        }

        fun clear(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SET)
                .remove(KEY_ZOOM)
                .remove(KEY_CX)
                .remove(KEY_CY)
                .apply()
        }

        /** Tamaño del recorte a zoom 1, como fracción del ancho y alto. */
        fun baseFractions(
            imageWidth: Int,
            imageHeight: Int,
            outputWidth: Int,
            outputHeight: Int
        ): Pair<Float, Float> {
            val imageAspect = imageWidth.coerceAtLeast(1).toFloat() /
                imageHeight.coerceAtLeast(1)
            val outputAspect = outputWidth.coerceAtLeast(1).toFloat() /
                outputHeight.coerceAtLeast(1)

            return if (outputAspect <= imageAspect) {
                (outputAspect / imageAspect) to 1f
            } else {
                1f to (imageAspect / outputAspect)
            }
        }

        /**
         * Rectángulo de origen que hay que dibujar para llenar una salida con
         * la proporción [outputWidth] × [outputHeight].
         */
        fun sourceRect(
            imageWidth: Int,
            imageHeight: Int,
            outputWidth: Int,
            outputHeight: Int,
            crop: WallpaperCrop
        ): RectF {
            val safe = crop.safe()
            val (baseWidth, baseHeight) = baseFractions(
                imageWidth,
                imageHeight,
                outputWidth,
                outputHeight
            )
            val width = (baseWidth / safe.zoom).coerceIn(0.001f, 1f)
            val height = (baseHeight / safe.zoom).coerceIn(0.001f, 1f)
            val centerX = safe.centerX.coerceIn(width / 2f, 1f - width / 2f)
            val centerY = safe.centerY.coerceIn(height / 2f, 1f - height / 2f)

            return RectF(
                (centerX - width / 2f) * imageWidth,
                (centerY - height / 2f) * imageHeight,
                (centerX + width / 2f) * imageWidth,
                (centerY + height / 2f) * imageHeight
            )
        }
    }
}
