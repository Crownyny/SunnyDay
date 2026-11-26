package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlin.math.min

/** Carga una foto de la galería, orientada y reducida a 1024 px como máximo. */
object PhotoLoader {

    fun load(context: Context, uri: Uri): Bitmap? {
        val maxDimension = 1024

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = min(1f, maxDimension.toFloat() / maxOf(width, height))
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }?.let { original ->
                val scale = min(
                    1f,
                    maxDimension.toFloat() / maxOf(original.width, original.height)
                )
                if (scale < 1f) {
                    val scaled = Bitmap.createScaledBitmap(
                        original,
                        (original.width * scale).toInt().coerceAtLeast(1),
                        (original.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    original.recycle()
                    scaled
                } else {
                    original
                }
            }
        }
    }
}
