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
import com.apppao.couplecanvas.data.DrawingRepository
import com.apppao.couplecanvas.data.WallpaperCrop
import com.apppao.couplecanvas.data.fitAllRects
import com.apppao.couplecanvas.data.latestDrawingBitmap
import kotlin.math.min

class PaoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = PaoEngine()

    private inner class PaoEngine : Engine() {

        private var bitmap: Bitmap? = null
        private var contentBitmap: Bitmap? = null
        private var contentBackground: Int? = null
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
            contentBitmap?.recycle()
            contentBitmap = null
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
            contentBitmap?.recycle()
            contentBitmap = null
            contentBackground = null
            runCatching {
                val repository = DrawingRepository(this@PaoWallpaperService)
                val rendered = repository.renderContent(repository.load(), maxDimension = 2048)
                contentBackground = rendered.outerBackground
                contentBitmap = rendered.bitmap
            }
        }

        private fun draw() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                val surfaceCanvas = holder.lockCanvas() ?: return
                canvas = surfaceCanvas
                surfaceCanvas.drawColor(Color.WHITE)

                val source = contentBitmap ?: bitmap ?: return
                val safe = WallpaperCrop.load(this@PaoWallpaperService)?.safe()
                    ?: WallpaperCrop()
                val backgroundColor = contentBackground
                    ?: runCatching { source.getPixel(0, 0) }.getOrDefault(Color.WHITE)
                surfaceCanvas.drawColor(backgroundColor)

                val (_, contain) = fitAllRects(
                    source.width,
                    source.height,
                    surfaceCanvas.width,
                    surfaceCanvas.height
                )
                val drawWidth = contain.width * safe.scale
                val drawHeight = contain.height * safe.scale
                val centerX =
                    surfaceCanvas.width / 2f + safe.offsetX * surfaceCanvas.width
                val centerY =
                    surfaceCanvas.height / 2f + safe.offsetY * surfaceCanvas.height
                val left = centerX - drawWidth / 2f
                val top = centerY - drawHeight / 2f

                surfaceCanvas.save()
                surfaceCanvas.clipRect(
                    0f,
                    0f,
                    surfaceCanvas.width.toFloat(),
                    surfaceCanvas.height.toFloat()
                )
                surfaceCanvas.drawBitmap(
                    source,
                    null,
                    RectF(left, top, left + drawWidth, top + drawHeight),
                    paint
                )
                surfaceCanvas.restore()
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
