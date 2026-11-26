package com.apppao.couplecanvas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.apppao.couplecanvas.MainActivity
import com.apppao.couplecanvas.R
import com.apppao.couplecanvas.data.latestDrawingBitmap
import kotlin.math.max

class PaoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, PaoWidgetProvider::class.java)
            )
            ids.forEach { widgetId ->
                updateWidget(context, manager, widgetId)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.pao_widget)

            val drawing = latestDrawingBitmap(context)
            if (drawing != null) {
                val options = manager.getAppWidgetOptions(widgetId)
                val density = context.resources.displayMetrics.density
                val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 320)
                val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 320)
                val targetWidth = (maxWidth * density).toInt().coerceIn(64, 600)
                val targetHeight = (maxHeight * density).toInt().coerceIn(64, 600)

                val scaled = centerCrop(drawing, targetWidth, targetHeight)
                views.setImageViewBitmap(R.id.widget_image, scaled)
            }

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_image, pendingIntent)

            manager.updateAppWidget(widgetId, views)
        }

        private fun centerCrop(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
            val scale = max(
                targetWidth.toFloat() / source.width,
                targetHeight.toFloat() / source.height
            )
            val scaledWidth = (source.width * scale).toInt().coerceAtLeast(1)
            val scaledHeight = (source.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)

            val x = ((scaledWidth - targetWidth) / 2).coerceAtLeast(0)
            val y = ((scaledHeight - targetHeight) / 2).coerceAtLeast(0)
            val cropWidth = targetWidth.coerceAtMost(scaledWidth)
            val cropHeight = targetHeight.coerceAtMost(scaledHeight)
            return Bitmap.createBitmap(scaled, x, y, cropWidth, cropHeight)
        }
    }
}
