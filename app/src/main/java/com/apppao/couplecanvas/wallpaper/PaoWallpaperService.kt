package com.apppao.couplecanvas.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.apppao.couplecanvas.data.ACTION_DRAWING_UPDATED
import com.apppao.couplecanvas.data.WallpaperCrop
import com.apppao.couplecanvas.data.latestDrawingBitmap
import kotlin.math.min

class PaoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = PaoEngine()

    private inner class PaoEngine : Engine() {

        private var bitmap: Bitmap? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                reload()
                draw()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            val filter = IntentFilter(ACTION_DRAWING_UPDATED)
            ContextCompat.registerReceiver(
                this@PaoWallpaperService,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            reload()
        }

        override fun onDestroy() {
            runCatching { unregisterReceiver(receiver) }
            bitmap?.recycle()
            bitmap = null
            super.onDestroy()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                reload()
                draw()
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            draw()
        }

        private fun reload() {
            bitmap?.recycle()
            bitmap = latestDrawingBitmap(this@PaoWallpaperService)
        }

        private fun draw() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                val surfaceCanvas = holder.lockCanvas() ?: return
                canvas = surfaceCanvas
                surfaceCanvas.drawColor(Color.WHITE)

                val drawing = bitmap ?: return
                val crop = WallpaperCrop.load(this@PaoWallpaperService)
                if (crop != null) {
                    // La superficie del fondo animado puede ser más ancha o
                    // cuadrada que la pantalla. El recorte se calcula con la
                    // proporción real de la pantalla y se centra en la superficie.
                    val metrics = resources.displayMetrics
                    val screenWidth = metrics.widthPixels.coerceAtLeast(1)
                    val screenHeight = metrics.heightPixels.coerceAtLeast(1)
                    val source = WallpaperCrop.sourceRect(
                        drawing.width,
                        drawing.height,
                        screenWidth,
                        screenHeight,
                        crop
                    )
                    val destinationHeight = surfaceCanvas.height.toFloat()
                    val destinationWidth =
                        destinationHeight * screenWidth / screenHeight
                    val fitScale = min(
                        1f,
                        surfaceCanvas.width / destinationWidth.coerceAtLeast(1f)
                    )
                    val fittedWidth = destinationWidth * fitScale
                    val fittedHeight = destinationHeight * fitScale
                    val left = (surfaceCanvas.width - fittedWidth) / 2f
                    val top = (surfaceCanvas.height - fittedHeight) / 2f
                    val destination = RectF(
                        left,
                        top,
                        left + fittedWidth,
                        top + fittedHeight
                    )

                    surfaceCanvas.save()
                    surfaceCanvas.clipRect(destination)
                    surfaceCanvas.drawBitmap(
                        drawing,
                        Rect(
                            source.left.toInt(),
                            source.top.toInt(),
                            source.right.toInt(),
                            source.bottom.toInt()
                        ),
                        destination,
                        paint
                    )
                    surfaceCanvas.restore()
                    return
                }

                val scale = min(
                    surfaceCanvas.width.toFloat() / drawing.width,
                    surfaceCanvas.height.toFloat() / drawing.height
                )
                val destinationWidth = drawing.width * scale
                val destinationHeight = drawing.height * scale
                val left = (surfaceCanvas.width - destinationWidth) / 2f
                val top = (surfaceCanvas.height - destinationHeight) / 2f
                surfaceCanvas.drawBitmap(
                    drawing,
                    null,
                    RectF(left, top, left + destinationWidth, top + destinationHeight),
                    paint
                )
            } catch (_: Exception) {
                // La superficie puede estar destruyéndose; se reintenta en el próximo cambio.
            } finally {
                if (canvas != null) {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }
        }
    }
}
