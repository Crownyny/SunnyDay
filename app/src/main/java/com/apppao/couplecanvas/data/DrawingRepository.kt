package com.apppao.couplecanvas.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.Base64
import com.apppao.couplecanvas.model.BrushPass
import com.apppao.couplecanvas.model.BrushType
import com.apppao.couplecanvas.model.Cap
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Drawing
import com.apppao.couplecanvas.model.Join
import com.apppao.couplecanvas.model.ShapeType
import com.apppao.couplecanvas.model.Stroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isDayMarker
import com.apppao.couplecanvas.model.isTool
import com.apppao.couplecanvas.model.outline
import com.apppao.couplecanvas.model.toolType
import com.apppao.couplecanvas.model.withPageSpace
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Resultado de renderizar todo el contenido, incluido lo que queda fuera del tablero. */
data class RenderedContent(
    val bitmap: Bitmap,
    val sourceLeft: Float,
    val sourceTop: Float,
    /** Píxeles de bitmap por unidad de coordenada del dibujo. */
    val scale: Float
)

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

        // Página canónica 3:4 si el dibujo aún no tiene tamaño: el mapeo de
        // trazos necesita una proporción estable, no la del bitmap de salida.
        val sourceWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else 1080
        val sourceHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else 1440
        val strokes = drawing.strokes.map { it.withPageSpace(sourceWidth, sourceHeight) }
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

        strokes.lastOrNull { it.isTool(StrokeTool.Background) }?.let { background ->
            drawBackground(canvas, background, sourceWidth, sourceHeight)
        }

        strokes
            .filter {
                !it.isTool(StrokeTool.Background) &&
                    !it.isTool(StrokeTool.BackgroundColor) &&
                    !it.isDayMarker
            }
            .forEach { stroke ->
                when {
                    stroke.isTool(StrokeTool.Fill) -> {
                        val point = stroke.points.firstOrNull()
                        if (point != null) {
                            val targetX = (offsetX + point.x * scale).toInt()
                            val targetY = (offsetY + point.y * scale).toInt()
                            floodFill(bitmap, targetX, targetY, stroke.colorArgb.toInt(), 16)
                        }
                    }

                    stroke.isTool(StrokeTool.Image) -> {
                        drawBackground(canvas, stroke, sourceWidth, sourceHeight)
                    }

                    else -> drawStroke(canvas, paint, stroke, backgroundColor)
                }
            }

        canvas.restore()
        return bitmap
    }

    /**
     * Renderiza el **contenido completo** del dibujo y lo compone en la pantalla
     * con el transform libre ([WallpaperCrop.scale] y desplazamiento), sobre un
     * fondo del color del lienzo. Es lo mismo que se ve en la vista del inicio.
     */
    fun renderCroppedToBitmap(
        drawing: Drawing,
        width: Int,
        height: Int,
        crop: WallpaperCrop
    ): Bitmap {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val safe = crop.safe()

        val rendered = renderContent(drawing, maxDimension = 2048)
        val output = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(backgroundColorOf(drawing))

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val (_, contain) = fitAllRects(
            rendered.bitmap.width,
            rendered.bitmap.height,
            safeWidth,
            safeHeight
        )
        val drawWidth = contain.width * safe.scale
        val drawHeight = contain.height * safe.scale
        val centerX = safeWidth / 2f + safe.offsetX * safeWidth
        val centerY = safeHeight / 2f + safe.offsetY * safeHeight
        val left = centerX - drawWidth / 2f
        val top = centerY - drawHeight / 2f

        canvas.save()
        canvas.clipRect(0f, 0f, safeWidth.toFloat(), safeHeight.toFloat())
        canvas.drawBitmap(
            rendered.bitmap,
            null,
            RectF(left, top, left + drawWidth, top + drawHeight),
            paint
        )
        canvas.restore()
        rendered.bitmap.recycle()
        return output
    }

    /**
     * Renderiza todo el contenido del dibujo, incluidos los trazos que quedaron
     * fuera del tablero (por ejemplo, al dibujar con Mover/zoom). El tablero es
     * una ventana sobre este bitmap; al arrastrar se descubre lo que hay fuera.
     */
    fun renderContent(
        drawing: Drawing,
        maxDimension: Int = 4096,
        pageWidth: Int = 0,
        pageHeight: Int = 0
    ): RenderedContent {
        val sourceWidth = pageWidth.takeIf { it > 0 }
            ?: drawing.canvasWidth.takeIf { it > 0 }
            ?: 1080
        val sourceHeight = pageHeight.takeIf { it > 0 }
            ?: drawing.canvasHeight.takeIf { it > 0 }
            ?: 1440
        val strokes = drawing.strokes.map { it.withPageSpace(sourceWidth, sourceHeight) }
        val bounds = contentBounds(strokes, sourceWidth, sourceHeight)
        val boundsWidth = bounds.width().coerceAtLeast(1f)
        val boundsHeight = bounds.height().coerceAtLeast(1f)
        val scale = min(1f, maxDimension / max(boundsWidth, boundsHeight))
        val bitmapWidth = ceil(boundsWidth * scale).toInt().coerceAtLeast(1)
        val bitmapHeight = ceil(boundsHeight * scale).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val backgroundColor = backgroundColorOf(drawing)
        canvas.drawColor(backgroundColor)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(-bounds.left, -bounds.top)

        strokes.lastOrNull { it.isTool(StrokeTool.Background) }?.let { background ->
            drawBackground(canvas, background, sourceWidth, sourceHeight)
        }

        strokes
            .filter {
                !it.isTool(StrokeTool.Background) &&
                    !it.isTool(StrokeTool.BackgroundColor) &&
                    !it.isDayMarker
            }
            .forEach { stroke ->
                when {
                    stroke.isTool(StrokeTool.Fill) -> {
                        val point = stroke.points.firstOrNull()
                        if (point != null) {
                            floodFill(
                                bitmap,
                                ((point.x - bounds.left) * scale).roundToInt(),
                                ((point.y - bounds.top) * scale).roundToInt(),
                                stroke.colorArgb.toInt(),
                                16
                            )
                        }
                    }

                    stroke.isTool(StrokeTool.Image) -> {
                        drawBackground(canvas, stroke, sourceWidth, sourceHeight)
                    }

                    else -> drawStroke(canvas, paint, stroke, backgroundColor)
                }
            }

        canvas.restore()
        return RenderedContent(
            bitmap = bitmap,
            sourceLeft = bounds.left,
            sourceTop = bounds.top,
            scale = scale
        )
    }

    /**
     * Dibuja solo los trazos que van por encima del fondo, con transparencia.
     * Se usa durante la colocación de una foto para ver el dibujo encima de ella.
     */
    fun renderForegroundToBitmap(drawing: Drawing, width: Int, height: Int): Bitmap {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Misma página canónica 3:4 que renderToBitmap si aún no hay tamaño.
        val sourceWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else 1080
        val sourceHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else 1440
        val strokes = drawing.strokes.map { it.withPageSpace(sourceWidth, sourceHeight) }
        val scale = min(
            safeWidth.toFloat() / sourceWidth.coerceAtLeast(1),
            safeHeight.toFloat() / sourceHeight.coerceAtLeast(1)
        )
        val offsetX = (safeWidth - sourceWidth * scale) / 2f
        val offsetY = (safeHeight - sourceHeight * scale) / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val backgroundColor = backgroundColorOf(drawing)

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        strokes
            .filter {
                !it.isTool(StrokeTool.Background) &&
                    !it.isTool(StrokeTool.BackgroundColor) &&
                    !it.isDayMarker &&
                    !it.isTool(StrokeTool.Fill)
            }
            .forEach { stroke ->
                if (stroke.isTool(StrokeTool.Image)) {
                    drawBackground(canvas, stroke, sourceWidth, sourceHeight)
                } else {
                    drawStroke(canvas, paint, stroke, backgroundColor)
                }
            }

        canvas.restore()
        return bitmap
    }

    private fun contentBounds(
        strokes: List<Stroke>,
        sourceWidth: Int,
        sourceHeight: Int
    ): RectF {
        var left = 0f
        var top = 0f
        var right = sourceWidth.toFloat()
        var bottom = sourceHeight.toFloat()

        strokes.forEach { stroke ->
            when (stroke.toolType) {
                StrokeTool.Background, StrokeTool.Image -> {
                    val imageBounds = backgroundBounds(stroke, sourceWidth, sourceHeight)
                    if (imageBounds != null) {
                        left = min(left, imageBounds.left)
                        top = min(top, imageBounds.top)
                        right = max(right, imageBounds.right)
                        bottom = max(bottom, imageBounds.bottom)
                    }
                }

                StrokeTool.BackgroundColor, StrokeTool.DayMarker -> Unit

                else -> {
                    val margin = when {
                        stroke.isTool(StrokeTool.Fill) -> 0f
                        stroke.eraser -> stroke.width * 1.5f
                        else -> stroke.width * BrushType.fromKey(stroke.brush).spec.maxWidthScale / 2f
                    }
                    stroke.points.forEach { point ->
                        left = min(left, point.x - margin)
                        top = min(top, point.y - margin)
                        right = max(right, point.x + margin)
                        bottom = max(bottom, point.y + margin)
                    }
                }
            }
        }

        // Límite de seguridad: un trazo perdidísimo no debe generar un bitmap enorme.
        left = max(left, -sourceWidth * 2f)
        top = max(top, -sourceHeight * 2f)
        right = min(right, sourceWidth * 3f)
        bottom = min(bottom, sourceHeight * 3f)

        return RectF(left, top, right, bottom)
    }

    private fun backgroundBounds(
        stroke: Stroke,
        width: Int,
        height: Int
    ): RectF? {
        val base64 = stroke.imageBase64 ?: return null
        val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        val fitScale = minOf(
            width.toFloat() / options.outWidth,
            height.toFloat() / options.outHeight
        )
        val imageScale = if (stroke.imageScale > 0f) stroke.imageScale else 1f
        val scale = fitScale * imageScale
        val destinationWidth = options.outWidth * scale
        val destinationHeight = options.outHeight * scale
        val left = (width - destinationWidth) / 2f + stroke.imageOffsetX
        val top = (height - destinationHeight) / 2f + stroke.imageOffsetY
        return RectF(left, top, left + destinationWidth, top + destinationHeight)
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
            .lastOrNull { it.isTool(StrokeTool.BackgroundColor) }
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

        if (stroke.isTool(StrokeTool.Emoji)) {
            val emoji = stroke.emoji
            if (!emoji.isNullOrEmpty()) {
                val a = points.first()
                val b = points.getOrElse(1) { a }
                drawEmojiGlyph(
                    canvas = canvas,
                    emoji = emoji,
                    left = minOf(a.x, b.x),
                    top = minOf(a.y, b.y),
                    right = maxOf(a.x, b.x),
                    bottom = maxOf(a.y, b.y),
                    rotation = stroke.rotation
                )
            }
            return
        }

        val shape = shapeOf(stroke)
        val brush = BrushType.fromKey(stroke.brush)
        val baseColor = if (stroke.eraser) backgroundColor else stroke.colorArgb.toInt()
        val baseWidth = if (stroke.eraser) stroke.width * 3f else stroke.width

        if (shape != null) {
            drawShape(canvas, paint, stroke, shape, points, brush, baseColor, baseWidth)
            return
        }

        val freehand = if (points.size > 1) freehandPath(points) else null
        val singleDot = points.size == 1

        for (pass in brush.spec.passes) {
            applyBrushPass(paint, brush, baseColor, baseWidth, pass)
            when {
                singleDot -> canvas.drawCircle(
                    points[0].x, points[0].y, paint.strokeWidth / 2f, paint
                )
                freehand != null -> canvas.drawPath(freehand, paint)
            }
        }
        paint.pathEffect = null
    }

    private fun drawShape(
        canvas: Canvas,
        paint: Paint,
        stroke: Stroke,
        shape: ShapeType,
        points: List<DrawPoint>,
        brush: BrushType,
        baseColor: Int,
        baseWidth: Float
    ) {
        val a = points.first()
        val b = points.getOrElse(1) { a }
        val centerX = (a.x + b.x) / 2f
        val centerY = (a.y + b.y) / 2f
        val path = shapePath(shape, points, stroke.segments)

        canvas.save()
        if (stroke.rotation != 0f) {
            canvas.rotate(stroke.rotation, centerX, centerY)
        }

        if (shape.closed && stroke.filled && !stroke.eraser) {
            paint.style = Paint.Style.FILL
            paint.color = baseColor
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
        } else {
            for (pass in brush.spec.passes) {
                applyBrushPass(paint, brush, baseColor, baseWidth, pass)
                canvas.drawPath(path, paint)
            }
        }

        paint.pathEffect = null
        canvas.restore()
    }

    private fun applyBrushPass(
        paint: Paint,
        brush: BrushType,
        baseColor: Int,
        baseWidth: Float,
        pass: BrushPass
    ) {
        paint.color = scaledAlpha(baseColor, pass.alphaScale)
        paint.strokeWidth = baseWidth * pass.widthScale
        paint.strokeCap = brush.spec.cap.toAndroidCap()
        paint.strokeJoin = brush.spec.join.toAndroidJoin()
        paint.pathEffect = if (pass.dashOn > 0f) {
            DashPathEffect(
                floatArrayOf(baseWidth * pass.dashOn, baseWidth * pass.dashOff),
                0f
            )
        } else {
            null
        }
    }

    /** Resuelve la forma de un trazo, incluyendo las claves heredadas line/rect/ellipse. */
    private fun shapeOf(stroke: Stroke): ShapeType? = when (stroke.toolType) {
        StrokeTool.Shape -> ShapeType.fromKey(stroke.shape)
        StrokeTool.Line -> ShapeType.Line
        StrokeTool.Rect -> ShapeType.Rect
        StrokeTool.Ellipse -> ShapeType.Ellipse
        else -> null
    }

    private fun shapePath(shape: ShapeType, points: List<DrawPoint>, segments: Int): Path {
        val a = points.firstOrNull() ?: return Path()
        val b = points.getOrElse(1) { a }
        val outline = shape.outline(a, b, segments)
        return Path().apply {
            val first = outline.firstOrNull() ?: return@apply
            moveTo(first.x, first.y)
            for (i in 1 until outline.size) {
                lineTo(outline[i].x, outline[i].y)
            }
            if (shape.closed) close()
        }
    }

    private fun freehandPath(points: List<DrawPoint>): Path {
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
        return path
    }

    private fun Cap.toAndroidCap(): Paint.Cap = when (this) {
        Cap.Round -> Paint.Cap.ROUND
        Cap.Square -> Paint.Cap.SQUARE
        Cap.Butt -> Paint.Cap.BUTT
    }

    private fun Join.toAndroidJoin(): Paint.Join = when (this) {
        Join.Round -> Paint.Join.ROUND
        Join.Bevel -> Paint.Join.BEVEL
        Join.Miter -> Paint.Join.MITER
    }

    private fun scaledAlpha(color: Int, scale: Float): Int {
        val alpha = (Color.alpha(color) * scale).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun savePng(bitmap: Bitmap): File {
        pngFile.outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        return pngFile
    }
}

/**
 * Dibuja un emoji ajustado a la caja [left, top, right, bottom], centrado y
 * opcionalmente rotado [rotation] grados alrededor del centro de la caja.
 */
fun drawEmojiGlyph(
    canvas: Canvas,
    emoji: String,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    rotation: Float
) {
    val width = right - left
    val height = bottom - top
    if (width <= 0f || height <= 0f) return

    val centerX = (left + right) / 2f
    val centerY = (top + bottom) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        textSize = minOf(width, height) * 0.92f
    }

    canvas.save()
    if (rotation != 0f) {
        canvas.rotate(rotation, centerX, centerY)
    }
    val baseline = centerY - (paint.ascent() + paint.descent()) / 2f
    canvas.drawText(emoji, centerX, baseline, paint)
    canvas.restore()
}
