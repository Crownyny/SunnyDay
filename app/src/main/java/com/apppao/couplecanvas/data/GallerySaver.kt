package com.apppao.couplecanvas.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Guarda el dibujo en la galería (Pictures/Pao). */
object GallerySaver {

    fun save(context: Context, bitmap: Bitmap): Uri {
        val name = "sunnyday_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveModern(context, bitmap, name)
        } else {
            saveLegacy(context, bitmap, name)
        }
    }

    private fun saveModern(context: Context, bitmap: Bitmap, name: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/SunnyDay"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("No se pudo crear la imagen en la galería")

        try {
            resolver.openOutputStream(uri)?.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    error("No se pudo escribir la imagen")
                }
            } ?: error("No se pudo abrir la imagen")

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(context: Context, bitmap: Bitmap, name: String): Uri {
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "SunnyDay"
        )
        if (!directory.exists()) directory.mkdirs()

        val file = File(directory, name)
        file.outputStream().use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                error("No se pudo escribir la imagen")
            }
        }

        val inserted = MediaStore.Images.Media.insertImage(
            context.contentResolver,
            file.absolutePath,
            name,
            "Dibujo de SunnyDay"
        )
        return if (inserted != null) Uri.parse(inserted) else Uri.fromFile(file)
    }
}
