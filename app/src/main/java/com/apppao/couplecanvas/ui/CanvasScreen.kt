package com.apppao.couplecanvas.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixOff
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.data.PhotoLoader
import com.apppao.couplecanvas.data.RenderedContent
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Stroke as DrawStroke
import com.apppao.couplecanvas.sync.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private enum class DrawTool(
    val key: String,
    val label: String,
    val icon: ImageVector
) {
    Brush("brush", "Pincel", Icons.Default.Brush),
    Line("line", "Línea", Icons.Default.ShowChart),
    Rectangle("rect", "Rect", Icons.Default.CropSquare),
    Ellipse("ellipse", "Círculo", Icons.Default.RadioButtonUnchecked),
    Fill("fill", "Bote", Icons.Default.FormatColorFill),
    Eyedropper("eyedropper", "Pipeta", Icons.Default.Colorize),
    Move("move", "Mover", Icons.Default.PanTool),
    Eraser("eraser", "Borrar", Icons.Default.AutoFixOff)
}

@Composable
fun CanvasScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density

    var color by remember { mutableStateOf(AppPalette.first()) }
    var brushWidth by remember { mutableFloatStateOf(8f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var tool by remember { mutableStateOf(DrawTool.Brush) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var renderedContent by remember { mutableStateOf<RenderedContent?>(null) }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var viewOffset by remember { mutableStateOf(Offset.Zero) }
    var viewScale by remember { mutableFloatStateOf(1f) }

    var pendingPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var pendingPhotoImage by remember { mutableStateOf<ImageBitmap?>(null) }
    var foregroundPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoAsBackground by remember { mutableStateOf(true) }
    var photoOffset by remember { mutableStateOf(Offset.Zero) }
    var photoScale by remember { mutableFloatStateOf(1f) }
    var isPlacingPhoto by remember { mutableStateOf(false) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val drawing = vm.drawing
    val backgroundColor = drawing.strokes
        .lastOrNull { it.tool == "background_color" }
        ?.colorArgb
        ?.let { Color(it.toInt()) }
        ?: Color.White
    val hasPhoto = drawing.strokes.any { it.tool == "background" }

    val sourceWidth = if (drawing.canvasWidth > 0) drawing.canvasWidth else canvasSize.width
    val sourceHeight = if (drawing.canvasHeight > 0) drawing.canvasHeight else canvasSize.height
    val fitScale = if (
        sourceWidth > 0 && sourceHeight > 0 &&
        canvasSize.width > 0 && canvasSize.height > 0
    ) {
        min(
            canvasSize.width.toFloat() / sourceWidth,
            canvasSize.height.toFloat() / sourceHeight
        )
    } else {
        1f
    }
    val fitOffsetX = (canvasSize.width - sourceWidth * fitScale) / 2f
    val fitOffsetY = (canvasSize.height - sourceHeight * fitScale) / 2f

    val toBoard: (Offset) -> Offset = { point ->
        Offset(
            (point.x - viewOffset.x) / viewScale,
            (point.y - viewOffset.y) / viewScale
        )
    }
    val toSource: (Offset) -> Offset = { point ->
        val board = toBoard(point)
        Offset(
            (board.x - fitOffsetX) / fitScale,
            (board.y - fitOffsetY) / fitScale
        )
    }

    LaunchedEffect(drawing) {
        val rendered = withContext(Dispatchers.Default) {
            vm.renderContent(drawing)
        }
        renderedContent = rendered
    }

    LaunchedEffect(isPlacingPhoto, photoAsBackground, drawing, canvasSize) {
        if (isPlacingPhoto && photoAsBackground &&
            canvasSize.width > 8 && canvasSize.height > 8
        ) {
            val bitmap = withContext(Dispatchers.Default) {
                vm.renderForeground(drawing, canvasSize.width, canvasSize.height)
            }
            foregroundPreview = bitmap.asImageBitmap()
        } else {
            foregroundPreview = null
        }
    }

    val saveResult: (Boolean) -> Unit = { ok ->
        Toast.makeText(
            context,
            if (ok) "Guardado en la galería" else "No se pudo guardar",
            Toast.LENGTH_SHORT
        ).show()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.saveToGallery(saveResult)
        } else {
            Toast.makeText(
                context,
                "Permiso de almacenamiento necesario",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val saveToGallery: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED

        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            vm.saveToGallery(saveResult)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    PhotoLoader.load(context, uri)
                }
                if (bitmap != null) {
                    pendingPhoto?.recycle()
                    pendingPhoto = bitmap
                    pendingPhotoImage = bitmap.asImageBitmap()
                    photoOffset = Offset.Zero
                    photoScale = 1f
                    viewOffset = Offset.Zero
                    viewScale = 1f
                    isPlacingPhoto = true
                } else {
                    Toast.makeText(
                        context,
                        "No se pudo cargar la foto",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val pickPhoto: (Boolean) -> Unit = { asBackground ->
        photoAsBackground = asBackground
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val cancelPhotoPlacement: () -> Unit = {
        pendingPhoto?.recycle()
        pendingPhoto = null
        pendingPhotoImage = null
        foregroundPreview = null
        isSavingPhoto = false
        isPlacingPhoto = false
    }

    val confirmPhotoPlacement: () -> Unit = {
        val bitmap = pendingPhoto
        if (bitmap != null && !isSavingPhoto) {
            isSavingPhoto = true
            val finish: (Boolean) -> Unit = { ok ->
                bitmap.recycle()
                pendingPhoto = null
                pendingPhotoImage = null
                foregroundPreview = null
                isSavingPhoto = false
                isPlacingPhoto = false
                if (!ok) {
                    Toast.makeText(
                        context,
                        "No se pudo guardar la imagen",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            if (photoAsBackground) {
                vm.setBackgroundPhoto(
                    bitmap = bitmap,
                    offsetX = photoOffset.x,
                    offsetY = photoOffset.y,
                    scale = photoScale,
                    canvasWidth = canvasSize.width,
                    canvasHeight = canvasSize.height,
                    onResult = finish
                )
            } else {
                vm.addOverlayImage(
                    bitmap = bitmap,
                    offsetX = photoOffset.x,
                    offsetY = photoOffset.y,
                    scale = photoScale,
                    canvasWidth = canvasSize.width,
                    canvasHeight = canvasSize.height,
                    onResult = finish
                )
            }
        }
    }

    BackHandler(enabled = isPlacingPhoto) {
        if (!isSavingPhoto) cancelPhotoPlacement()
    }

    val commitColor = color.copy(alpha = opacity).toArgb().toLong() and 0xFFFFFFFFL

    val commitFill: (Offset) -> Unit = { offset ->
        val point = toSource(offset)
        vm.commitStroke(
            DrawStroke(
                points = listOf(DrawPoint(point.x, point.y)),
                colorArgb = commitColor,
                width = 0f,
                tool = "fill"
            ),
            canvasSize.width,
            canvasSize.height
        )
    }

    val sampleColor: (Offset) -> Unit = { offset ->
        val rendered = renderedContent
        if (rendered != null && rendered.bitmap.width > 0 && rendered.bitmap.height > 0) {
            val source = toSource(offset)
            val x = ((source.x - rendered.sourceLeft) * rendered.scale)
                .toInt()
                .coerceIn(0, rendered.bitmap.width - 1)
            val y = ((source.y - rendered.sourceTop) * rendered.scale)
                .toInt()
                .coerceIn(0, rendered.bitmap.height - 1)
            val pixel = rendered.bitmap.getPixel(x, y)
            color = Color(pixel)
            vm.rememberColor(pixel.toLong() and 0xFFFFFFFFL)
            tool = DrawTool.Brush
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (isPlacingPhoto) {
                        if (!isSavingPhoto) cancelPhotoPlacement()
                    } else {
                        vm.saveNow()
                        onBack()
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(
                text = if (isPlacingPhoto) "Colocar imagen" else "Dibujo",
                style = MaterialTheme.typography.titleMedium
            )
            if (isPlacingPhoto) {
                Spacer(Modifier.weight(1f))
            } else {
                if (vm.roomCode != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when (vm.syncStatus) {
                                    SyncStatus.Connected -> Color(0xFF2E9E5B)
                                    SyncStatus.Connecting -> Color(0xFFE0A020)
                                    SyncStatus.Disconnected -> Color(0xFF8A8A8A)
                                }
                            )
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.undo() }) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer")
                }
                IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Rehacer")
                }
                IconButton(onClick = { vm.clear() }) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Limpiar")
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val boardRatio = 3f / 4f
            val boardWidth = minOf(maxWidth, maxHeight * boardRatio)
            val boardHeight = boardWidth / boardRatio

            Box(
                modifier = Modifier
                    .width(boardWidth)
                    .height(boardHeight)
                    .clip(RoundedCornerShape(20.dp))
                    .background(backgroundColor)
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(isPlacingPhoto, tool, color, brushWidth, opacity) {
                    if (isPlacingPhoto) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            photoOffset += pan
                            photoScale = (photoScale * zoom).coerceIn(0.25f, 3f)
                        }
                    } else {
                    when (tool) {
                        DrawTool.Fill -> detectTapGestures { offset ->
                            commitFill(offset)
                        }

                        DrawTool.Eyedropper -> detectTapGestures { offset ->
                            sampleColor(offset)
                        }

                        DrawTool.Move -> detectTransformGestures { centroid, pan, zoom, _ ->
                            val oldScale = viewScale
                            val newScale = (viewScale * zoom).coerceIn(0.25f, 5f)
                            val factor = newScale / oldScale
                            viewOffset = centroid - (centroid - viewOffset) * factor + pan
                            viewScale = newScale
                        }

                        else -> detectDragGestures(
                            onDragStart = { offset ->
                                if (tool != DrawTool.Move) {
                                    currentPoints.clear()
                                    currentPoints.add(offset)
                                    dragStart = offset
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (tool == DrawTool.Move) {
                                    viewOffset += dragAmount
                                } else {
                                    when (tool) {
                                        DrawTool.Brush, DrawTool.Eraser ->
                                            currentPoints.add(change.position)

                                        else -> {
                                            val start = dragStart
                                                ?: currentPoints.firstOrNull()
                                                ?: change.position
                                            currentPoints.clear()
                                            currentPoints.add(start)
                                            currentPoints.add(change.position)
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                if (tool != DrawTool.Move) {
                                    val points = currentPoints.toList()
                                    if (points.isNotEmpty()) {
                                        val documentPoints = when (tool) {
                                            DrawTool.Brush, DrawTool.Eraser ->
                                                points.map {
                                                    val p = toSource(it)
                                                    DrawPoint(p.x, p.y)
                                                }

                                            else -> {
                                                val first = toSource(points.first())
                                                val last = toSource(points.last())
                                                listOf(
                                                    DrawPoint(first.x, first.y),
                                                    DrawPoint(last.x, last.y)
                                                )
                                            }
                                        }

                                        vm.commitStroke(
                                            DrawStroke(
                                                points = documentPoints,
                                                colorArgb = commitColor,
                                                width = brushWidth * density,
                                                eraser = tool == DrawTool.Eraser,
                                                tool = tool.key
                                            ),
                                            canvasSize.width,
                                            canvasSize.height
                                        )
                                    }
                                }
                                currentPoints.clear()
                                dragStart = null
                            },
                            onDragCancel = {
                                currentPoints.clear()
                                dragStart = null
                            }
                        )
                    }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(backgroundColor)
                val photo = pendingPhotoImage
                if (isPlacingPhoto && photo != null && photoAsBackground) {
                    val fit = min(
                        size.width / photo.width.toFloat(),
                        size.height / photo.height.toFloat()
                    )
                    val drawScale = fit * photoScale
                    val drawWidth = photo.width * drawScale
                    val drawHeight = photo.height * drawScale
                    val left = (size.width - drawWidth) / 2f + photoOffset.x
                    val top = (size.height - drawHeight) / 2f + photoOffset.y
                    drawImage(
                        image = photo,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(photo.width, photo.height),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(drawWidth.roundToInt(), drawHeight.roundToInt()),
                        filterQuality = FilterQuality.High
                    )
                    foregroundPreview?.let { foreground ->
                        drawImage(
                            image = foreground,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(
                                size.width.roundToInt().coerceAtLeast(1),
                                size.height.roundToInt().coerceAtLeast(1)
                            ),
                            filterQuality = FilterQuality.High
                        )
                    }
                } else {
                    renderedContent?.let { rendered ->
                        val image = rendered.bitmap.asImageBitmap()
                        val bitmapScale = fitScale / rendered.scale
                        val baseLeft = fitOffsetX + rendered.sourceLeft * fitScale
                        val baseTop = fitOffsetY + rendered.sourceTop * fitScale
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(
                                (viewOffset.x + baseLeft * viewScale).roundToInt(),
                                (viewOffset.y + baseTop * viewScale).roundToInt()
                            ),
                            dstSize = IntSize(
                                (image.width * bitmapScale * viewScale)
                                    .roundToInt()
                                    .coerceAtLeast(1),
                                (image.height * bitmapScale * viewScale)
                                    .roundToInt()
                                    .coerceAtLeast(1)
                            ),
                            filterQuality = FilterQuality.High
                        )
                    }

                    if (isPlacingPhoto && photo != null) {
                        val fit = min(
                            size.width / photo.width.toFloat(),
                            size.height / photo.height.toFloat()
                        )
                        val drawScale = fit * photoScale
                        val drawWidth = photo.width * drawScale
                        val drawHeight = photo.height * drawScale
                        val left = (size.width - drawWidth) / 2f + photoOffset.x
                        val top = (size.height - drawHeight) / 2f + photoOffset.y
                        drawImage(
                            image = photo,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(photo.width, photo.height),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(
                                drawWidth.roundToInt(),
                                drawHeight.roundToInt()
                            ),
                            filterQuality = FilterQuality.High
                        )
                    }

                    if (currentPoints.isNotEmpty()) {
                    val previewColor = if (tool == DrawTool.Eraser) {
                        backgroundColor
                    } else {
                        color.copy(alpha = opacity)
                    }
                    val widthPx =
                        (if (tool == DrawTool.Eraser) brushWidth * 3f else brushWidth) *
                            density * fitScale * viewScale

                    when (tool) {
                        DrawTool.Line -> {
                            if (currentPoints.size >= 2) {
                                drawLine(
                                    color = previewColor,
                                    start = currentPoints.first(),
                                    end = currentPoints.last(),
                                    strokeWidth = widthPx,
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        DrawTool.Rectangle -> {
                            if (currentPoints.size >= 2) {
                                val a = currentPoints.first()
                                val b = currentPoints.last()
                                drawRect(
                                    color = previewColor,
                                    topLeft = Offset(min(a.x, b.x), min(a.y, b.y)),
                                    size = Size(abs(b.x - a.x), abs(b.y - a.y)),
                                    style = StrokeStyle(width = widthPx)
                                )
                            }
                        }

                        DrawTool.Ellipse -> {
                            if (currentPoints.size >= 2) {
                                val a = currentPoints.first()
                                val b = currentPoints.last()
                                drawOval(
                                    color = previewColor,
                                    topLeft = Offset(min(a.x, b.x), min(a.y, b.y)),
                                    size = Size(abs(b.x - a.x), abs(b.y - a.y)),
                                    style = StrokeStyle(width = widthPx)
                                )
                            }
                        }

                        else -> {
                            val path = Path().apply {
                                moveTo(currentPoints[0].x, currentPoints[0].y)
                                for (index in 1 until currentPoints.size) {
                                    lineTo(currentPoints[index].x, currentPoints[index].y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = previewColor,
                                style = StrokeStyle(
                                    width = widthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
                }
            }
            if (isPlacingPhoto) {
                Text(
                    text = "Arrastra para mover · Pellizca para acercar",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!isPlacingPhoto && tool == DrawTool.Move) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Arrastra · Pellizca para zoom",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(viewScale * 100).roundToInt()} %",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrawTool.entries.forEach { candidate ->
                    ToolButton(
                        tool = candidate,
                        selected = tool == candidate,
                        onClick = {
                            if (tool == candidate && candidate == DrawTool.Move) {
                                viewOffset = Offset.Zero
                                viewScale = 1f
                            } else {
                                tool = candidate
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorSwatch(color = color, onClick = { showColorPicker = true })
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.LineWeight,
                    contentDescription = "Grosor",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Slider(
                    value = brushWidth,
                    onValueChange = { brushWidth = it },
                    valueRange = 2f..40f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = brushWidth.roundToInt().toString(),
                    style = MaterialTheme.typography.labelSmall
                )
                IconButton(onClick = { showMore = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Más")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Opacity,
                    contentDescription = "Opacidad",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Slider(
                    value = opacity,
                    onValueChange = { opacity = it },
                    valueRange = 0.1f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = "${(opacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.width(48.dp))
            }
        }

        if (isPlacingPhoto) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(enabled = true, onClick = {})
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (!isSavingPhoto) cancelPhotoPlacement() },
                    enabled = !isSavingPhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = confirmPhotoPlacement,
                    enabled = !isSavingPhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Colocar")
                }
            }
        }
        }
    }

    if (showColorPicker) {
        ColorPickerSheet(
            initialColor = color,
            recentColors = vm.recentColors,
            onDismiss = { showColorPicker = false },
            onPick = { picked ->
                color = picked
                vm.rememberColor(picked.toArgb().toLong() and 0xFFFFFFFFL)
                if (tool == DrawTool.Eraser) tool = DrawTool.Brush
                showColorPicker = false
            }
        )
    }

    if (showMore) {
        MoreActionsSheet(
            hasPhoto = hasPhoto,
            currentBackgroundArgb = backgroundColor.toArgb().toLong() and 0xFFFFFFFFL,
            onDismiss = { showMore = false },
            onPhoto = {
                showMore = false
                pickPhoto(true)
            },
            onOverlayImage = {
                showMore = false
                pickPhoto(false)
            },
            onRemovePhoto = { vm.removeBackgroundPhoto() },
            onSave = {
                showMore = false
                saveToGallery()
            },
            onBackgroundColor = { vm.setBackgroundColor(it) }
        )
    }
}

@Composable
private fun ToolButton(
    tool: DrawTool,
    selected: Boolean,
    onClick: () -> Unit
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .width(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = tool.icon,
            contentDescription = tool.label,
            tint = content,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun ColorSwatch(color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(color)
            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .clickable(onClick = onClick)
    )
}
