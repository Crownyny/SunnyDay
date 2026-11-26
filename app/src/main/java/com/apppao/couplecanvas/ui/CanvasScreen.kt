package com.apppao.couplecanvas.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Stroke as DrawStroke
import com.apppao.couplecanvas.sync.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

private val Palette = listOf(
    Color(0xFF111111),
    Color(0xFF5B5B5B),
    Color(0xFFE85D8B),
    Color(0xFFD81B60),
    Color(0xFF8B7BD8),
    Color(0xFF4C9AFF),
    Color(0xFF26C6DA),
    Color(0xFF26A69A),
    Color(0xFF37B26C),
    Color(0xFF9CCC65),
    Color(0xFFFFB020),
    Color(0xFFE53935)
)

private enum class DrawTool(val key: String, val label: String) {
    Brush("brush", "Pincel"),
    Line("line", "Línea"),
    Rectangle("rect", "Rectángulo"),
    Ellipse("ellipse", "Círculo"),
    Fill("fill", "Bote"),
    Eraser("eraser", "Borrador")
}

@Composable
fun CanvasScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density

    var color by remember { mutableStateOf(Palette.first()) }
    var brushWidth by remember { mutableFloatStateOf(8f) }
    var tool by remember { mutableStateOf(DrawTool.Brush) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var committed by remember { mutableStateOf<ImageBitmap?>(null) }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var toolsExpanded by remember { mutableStateOf(true) }
    var showColorPicker by remember { mutableStateOf(false) }

    val drawing = vm.drawing
    val hasBackground = drawing.strokes.any { it.tool == "background" }

    LaunchedEffect(drawing, canvasSize) {
        if (canvasSize.width > 8 && canvasSize.height > 8) {
            val bitmap = withContext(Dispatchers.Default) {
                vm.render(drawing, canvasSize.width, canvasSize.height)
            }
            committed = bitmap.asImageBitmap()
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
            vm.setBackgroundPhoto(uri, canvasSize.width, canvasSize.height) { ok ->
                Toast.makeText(
                    context,
                    if (ok) "Foto añadida al lienzo" else "No se pudo cargar la foto",
                    Toast.LENGTH_SHORT
                ).show()
            }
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
            IconButton(onClick = { vm.saveNow(); onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(
                text = "Dibujo",
                style = MaterialTheme.typography.titleMedium
            )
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
                Icon(Icons.Default.Delete, contentDescription = "Limpiar")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .onSizeChanged { canvasSize = it }
                .pointerInput(color, brushWidth, tool) {
                    if (tool == DrawTool.Fill) {
                        detectTapGestures { offset ->
                            vm.commitStroke(
                                DrawStroke(
                                    points = listOf(DrawPoint(offset.x, offset.y)),
                                    colorArgb = color.toArgb().toLong() and 0xFFFFFFFFL,
                                    width = 0f,
                                    eraser = false,
                                    tool = "fill"
                                ),
                                canvasSize.width,
                                canvasSize.height
                            )
                        }
                    } else {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPoints.clear()
                                currentPoints.add(offset)
                                dragStart = offset
                            },
                            onDrag = { change, _ ->
                                change.consume()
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
                            },
                            onDragEnd = {
                                val points = currentPoints.toList()
                                if (points.isNotEmpty()) {
                                    val documentPoints = when (tool) {
                                        DrawTool.Brush, DrawTool.Eraser ->
                                            points.map { DrawPoint(it.x, it.y) }

                                        else -> listOf(
                                            DrawPoint(points.first().x, points.first().y),
                                            DrawPoint(points.last().x, points.last().y)
                                        )
                                    }

                                    vm.commitStroke(
                                        DrawStroke(
                                            points = documentPoints,
                                            colorArgb = color.toArgb().toLong() and 0xFFFFFFFFL,
                                            width = brushWidth * density,
                                            eraser = tool == DrawTool.Eraser,
                                            tool = tool.key
                                        ),
                                        canvasSize.width,
                                        canvasSize.height
                                    )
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
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color.White)
                committed?.let { image -> drawImage(image) }

                if (currentPoints.isNotEmpty()) {
                    val previewColor = if (tool == DrawTool.Eraser) Color.White else color
                    val widthPx = (if (tool == DrawTool.Eraser) brushWidth * 3f else brushWidth) * density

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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { toolsExpanded = !toolsExpanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Herramientas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (tool == DrawTool.Fill) {
                        tool.label
                    } else {
                        "${tool.label} · ${brushWidth.toInt()} dp"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (toolsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (toolsExpanded) "Contraer" else "Expandir"
                )
            }

            if (toolsExpanded) {
                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrawTool.entries.forEach { candidate ->
                        FilterChip(
                            selected = tool == candidate,
                            onClick = { tool = candidate },
                            label = { Text(candidate.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Palette.forEach { paletteColor ->
                        Box(
                            modifier = Modifier
                                .size(if (paletteColor == color) 34.dp else 28.dp)
                                .clip(CircleShape)
                                .background(paletteColor)
                                .border(
                                    width = if (paletteColor == color) 3.dp else 1.dp,
                                    color = if (paletteColor == color) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color(0x33000000)
                                    },
                                    shape = CircleShape
                                )
                                .clickable {
                                    color = paletteColor
                                    if (tool == DrawTool.Eraser) tool = DrawTool.Brush
                                }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color.Red,
                                        Color.Yellow,
                                        Color.Green,
                                        Color.Cyan,
                                        Color.Blue,
                                        Color.Magenta,
                                        Color.Red
                                    )
                                )
                            )
                            .clickable { showColorPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Grosor",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = brushWidth,
                        onValueChange = { brushWidth = it },
                        valueRange = 2f..40f,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    )
                    Text(
                        text = brushWidth.toInt().toString(),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Foto")
                    }

                    if (hasBackground) {
                        OutlinedButton(
                            onClick = { vm.removeBackgroundPhoto() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Quitar foto")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = saveToGallery,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Guardar en galería")
                }
            }
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            initial = color,
            onDismiss = { showColorPicker = false },
            onPick = { picked ->
                color = picked
                if (tool == DrawTool.Eraser) tool = DrawTool.Brush
                showColorPicker = false
            }
        )
    }
}

@Composable
private fun ColorPickerDialog(
    initial: Color,
    onDismiss: () -> Unit,
    onPick: (Color) -> Unit
) {
    val hsv = remember(initial) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }

    val current = Color.hsv(hue % 360f, saturation, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Color personalizado") },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(current)
                )
                Spacer(Modifier.height(12.dp))
                Text("Tono", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f
                )
                Text("Saturación", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = saturation,
                    onValueChange = { saturation = it },
                    valueRange = 0f..1f
                )
                Text("Brillo", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0f..1f
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(current) }) {
                Text("Elegir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
