package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Base64
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Stroke
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

const val DRAWING_JSON_FILE = "drawing.json"
const val DRAWING_PNG_FILE = "latest_drawing.png"
const val ACTION_DRAWING_UPDATED = "com.apppao.couplecanvas.action.DRAWING_UPDATED"

/** Bitmap del último dibujo guardado, o null si todavía no hay ninguno. */
fun latestDrawingBitmap(context: Context): Bitmap? {
    val file = File(context.filesDir, DRAWING_PNG_FILE)
    if (!file.exists()) return null
    return BitmapFactory.decodeFile(file.absolutePath)
}

/** Avisa al widget y al fondo animado de que el dibujo cambió. */
fun notifyDrawingUpdated(context: Context) {
    context.sendBroadcast(
        android.content.Intent(ACTION_DRAWING_UPDATED).setPackage(context.packageName)
    )
}

class DrawingRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val drawingFile = File(context.filesDir, DRAWING_JSON_FILE)
    private val pngFile = File(context.filesDir, DRAWING_PNG_FILE)

    fun load(): Drawing {
        val loaded = runCatching {
            if (!drawingFile.exists()) Drawing()
            else json.decodeFromString(Drawing.serializer(), drawingFile.readText())
        }.getOrDefault(Drawing())

        var migrated = false
        val strokes = loaded.strokes.mapIndexed { index, stroke ->
            if (stroke.id.isBlank()) {
                migrated = true
                stroke.copy(
                    id = UUID.randomUUID().toString(),
                    createdAt = if (stroke.createdAt > 0) {
                        stroke.createdAt
                    } else {
                        System.currentTimeMillis() + index
                    }
                )
            } else {
                stroke
            }
        }

        val drawing = loaded.copy(strokes = strokes)
        if (migrated) runCatching { save(drawing) }
        return drawing
    }

    fun save(drawing: Drawing) {
        drawingFile.writeText(json.encodeToString(Drawing.serializer(), drawing))
    }

    fun renderToBitmap(drawing: Drawing, width: Int, height: Int): Bitmap {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val backgroundColor = backgroundColorOf(drawing)
        canvas.drawColor(backgroundColor)

        val sourceWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else safeWidth
        val sourceHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else safeHeight
        val scale = minOf(
            safeWidth.toFloat() / sourceWidth,
            safeHeight.toFloat() / sourceHeight
        )
        val offsetX = (safeWidth - sourceWidth * scale) / 2f
        val offsetY = (safeHeight - sourceHeight * scale) / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        drawing.strokes.lastOrNull { it.tool == "background" }?.let { background ->
            drawBackground(canvas, background, sourceWidth, sourceHeight)
        }

        drawing.strokes
            .filter {
                it.tool != "background" &&
                    it.tool != "background_color" &&
                    it.tool != "day_marker"
            }
            .forEach { stroke ->
                if (stroke.tool == "fill") {
                    val point = stroke.points.firstOrNull()
                    if (point != null) {
                        val targetX = (offsetX + point.x * scale).toInt()
                        val targetY = (offsetY + point.y * scale).toInt()
                        floodFill(bitmap, targetX, targetY, stroke.colorArgb.toInt(), 16)
                    }
                } else {
                    drawStroke(canvas, paint, stroke, backgroundColor)
                }
            }

        canvas.restore()
        return bitmap
    }

    private fun drawBackground(canvas: Canvas, stroke: Stroke, width: Int, height: Int) {
        val base64 = stroke.imageBase64 ?: return
        val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return
        val image = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return

        val fitScale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val imageScale = if (stroke.imageScale > 0f) stroke.imageScale else 1f
        val scale = fitScale * imageScale
        val destinationWidth = image.width * scale
        val destinationHeight = image.height * scale
        val left = (width - destinationWidth) / 2f + stroke.imageOffsetX
        val top = (height - destinationHeight) / 2f + stroke.imageOffsetY
        val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        canvas.drawBitmap(
            image,
            null,
            RectF(left, top, left + destinationWidth, top + destinationHeight),
            imagePaint
        )
        image.recycle()
    }

    private fun floodFill(bitmap: Bitmap, startX: Int, startY: Int, color: Int, tolerance: Int) {
        val width = bitmap.width
        val height = bitmap.height
        if (startX !in 0 until width || startY !in 0 until height) return

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val start = startY * width + startX
        val target = pixels[start]
        if (target == color) return

        val visited = BooleanArray(pixels.size)
        val stack = IntArray(pixels.size)
        var top = 0
        stack[top++] = start
        visited[start] = true

        while (top > 0) {
            val index = stack[--top]
            val pixel = pixels[index]
            if (!isClose(pixel, target, tolerance)) continue
            pixels[index] = blend(color, pixels[index])

            val x = index % width
            val y = index / width

            if (x > 0) {
                val neighbor = index - 1
                if (!visited[neighbor] && isClose(pixels[neighbor], target, tolerance)) {
                    visited[neighbor] = true
                    stack[top++] = neighbor
                }
            }
            if (x < width - 1) {
                val neighbor = index + 1
                if (!visited[neighbor] && isClose(pixels[neighbor], target, tolerance)) {
                    visited[neighbor] = true
                    stack[top++] = neighbor
                }
            }
            if (y > 0) {
                val neighbor = index - width
                if (!visited[neighbor] && isClose(pixels[neighbor], target, tolerance)) {
                    visited[neighbor] = true
                    stack[top++] = neighbor
                }
            }
            if (y < height - 1) {
                val neighbor = index + width
                if (!visited[neighbor] && isClose(pixels[neighbor], target, tolerance)) {
                    visited[neighbor] = true
                    stack[top++] = neighbor
                }
            }
        }

        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }

    private fun isClose(a: Int, b: Int, tolerance: Int): Boolean =
        abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance &&
            abs(Color.alpha(a) - Color.alpha(b)) <= tolerance

    private fun blend(source: Int, destination: Int): Int {
        val alpha = Color.alpha(source)
        if (alpha == 255) return source
        if (alpha == 0) return destination

        val inverse = 255 - alpha
        val red = (Color.red(source) * alpha + Color.red(destination) * inverse) / 255
        val green = (Color.green(source) * alpha + Color.green(destination) * inverse) / 255
        val blue = (Color.blue(source) * alpha + Color.blue(destination) * inverse) / 255
        return Color.argb(255, red, green, blue)
    }

    private fun backgroundColorOf(drawing: Drawing): Int =
        drawing.strokes
            .lastOrNull { it.tool == "background_color" }
            ?.colorArgb
            ?.toInt()
            ?: Color.WHITE

    private fun drawStroke(
        canvas: Canvas,
        paint: Paint,
        stroke: Stroke,
        backgroundColor: Int
    ) {
        val points = stroke.points
        if (points.isEmpty()) return

        paint.color = if (stroke.eraser) backgroundColor else stroke.colorArgb.toInt()
        paint.strokeWidth = if (stroke.eraser) stroke.width * 3f else stroke.width

        when (stroke.tool) {
            "line" -> {
                if (points.size >= 2) {
                    canvas.drawLine(points[0].x, points[0].y, points[1].x, points[1].y, paint)
                }
            }

            "rect" -> {
                if (points.size >= 2) {
                    val left = min(points[0].x, points[1].x)
                    val top = min(points[0].y, points[1].y)
                    val right = max(points[0].x, points[1].x)
                    val bottom = max(points[0].y, points[1].y)
                    canvas.drawRect(left, top, right, bottom, paint)
                }
            }

            "ellipse" -> {
                if (points.size >= 2) {
                    val left = min(points[0].x, points[1].x)
                    val top = min(points[0].y, points[1].y)
                    val right = max(points[0].x, points[1].x)
                    val bottom = max(points[0].y, points[1].y)
                    canvas.drawOval(RectF(left, top, right, bottom), paint)
                }
            }

            else -> {
                if (points.size == 1) {
                    canvas.drawCircle(points[0].x, points[0].y, paint.strokeWidth / 2f, paint)
                    return
                }

                val path = Path()
                path.moveTo(points[0].x, points[0].y)
                for (i in 1 until points.size) {
                    val previous = points[i - 1]
                    val current = points[i]
                    val midX = (previous.x + current.x) / 2f
                    val midY = (previous.y + current.y) / 2f
                    path.quadTo(previous.x, previous.y, midX, midY)
                }
                val last = points.last()
                path.lineTo(last.x, last.y)
                canvas.drawPath(path, paint)
            }
        }
    }

    fun savePng(bitmap: Bitmap): File {
        pngFile.outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        return pngFile
    }
}
