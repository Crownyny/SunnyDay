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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixOff
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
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
import com.apppao.couplecanvas.data.drawEmojiGlyph
import com.apppao.couplecanvas.model.BrushType
import com.apppao.couplecanvas.model.Cap
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Join
import com.apppao.couplecanvas.model.ShapeType
import com.apppao.couplecanvas.model.Stroke as DrawStroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isTool
import com.apppao.couplecanvas.model.outline
import com.apppao.couplecanvas.sync.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DrawTool(
    val key: String,
    val label: String,
    val icon: ImageVector
) {
    Brush("brush", "Dibujar", Icons.Default.Brush),
    Shape("shape", "Formas", Icons.Default.Category),
    Emoji("emoji", "Emoji", Icons.Default.Face),
    Fill("fill", "Rellenar", Icons.Default.FormatColorFill),
    Eraser("eraser", "Borrar", Icons.Default.AutoFixOff),
    Move("move", "Mover", Icons.Default.PanTool),
    Eyedropper("eyedropper", "Pipeta", Icons.Default.Colorize)
}

/** Grupo de emojis para el selector. */
private data class EmojiCategory(val label: String, val emojis: List<String>)

/** Emojis disponibles, agrupados por categoría para un selector más ordenado. */
private val EmojiCategories = listOf(
    EmojiCategory(
        "Amor",
        listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🤍", "🖤", "🤎", "💔",
            "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟", "💌",
            "😍", "🥰", "😘", "💋", "🌹", "💐", "💍", "🥂",
            "👩‍❤️‍👨", "👩‍❤️‍💋‍👨", "💏", "💑"
        )
    ),
    EmojiCategory(
        "Caritas",
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃",
            "😉", "😊", "😇", "🥲", "😍", "🥰", "😘", "😗", "😙", "😚",
            "😋", "😛", "😜", "🤪", "😝", "🤗", "🤭", "🤫", "🤔", "😐",
            "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔", "😪", "🤤",
            "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🥵", "🥶", "😵", "🤯",
            "🤠", "🥳", "😎", "🤓", "🧐", "😕", "😟", "🙁", "☹️", "😮",
            "😲", "😳", "🥺", "😦", "😧", "😨", "😰", "😥", "😢", "😭",
            "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱", "😤", "😡",
            "😠", "🤬", "😈", "👿", "💀", "🤡", "👻", "👽", "🤖"
        )
    ),
    EmojiCategory(
        "Animales",
        listOf(
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯",
            "🦁", "🐮", "🐷", "🐸", "🐵", "🙈", "🙉", "🙊", "🐔", "🐧",
            "🐦", "🐤", "🦆", "🦅", "🦉", "🦄", "🐝", "🦋", "🐌", "🐞",
            "🐢", "🐍", "🦎", "🐙", "🦑", "🦀", "🐠", "🐟", "🐬", "🐳",
            "🦈", "🐊", "🐘", "🦒", "🦓", "🐎", "🐑", "🐐", "🦌", "🐕",
            "🐈", "🐓", "🦃", "🕊️", "🐇", "🦔", "🐿️", "🦦", "🦥", "🐾"
        )
    ),
    EmojiCategory(
        "Naturaleza",
        listOf(
            "🌸", "🌷", "🌺", "🌻", "🌼", "🌹", "🥀", "💐", "🌱", "🌿",
            "☘️", "🍀", "🍁", "🍂", "🍃", "🌾", "🌵", "🌴", "🌳", "🌲",
            "🪴", "🏵️", "💮", "🌈", "☀️", "🌤️", "⛅", "🌥️", "☁️", "🌦️",
            "🌧️", "⛈️", "🌩️", "❄️", "☃️", "⛄", "🌬️", "💨", "🌪️", "🌫️",
            "🌊", "🌙", "🌛", "🌜", "🌝", "🌞", "⭐", "🌟", "✨", "💫",
            "☄️", "🌠", "🪐", "🌌", "🔥", "💧", "🌋", "🏔️", "🌅", "🌄"
        )
    ),
    EmojiCategory(
        "Comida",
        listOf(
            "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐", "🍈",
            "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🍆", "🥑", "🥦",
            "🥬", "🥒", "🌶️", "🌽", "🥕", "🧄", "🧅", "🥔", "🍠", "🥐",
            "🍞", "🥖", "🥨", "🧀", "🥚", "🍳", "🧈", "🥞", "🧇", "🥓",
            "🍔", "🍟", "🍕", "🌭", "🥪", "🌮", "🌯", "🥗", "🍝", "🍜",
            "🍲", "🍣", "🍤", "🍦", "🍧", "🍨", "🍩", "🍪", "🎂", "🍰",
            "🧁", "🥧", "🍫", "🍬", "🍭", "🍮", "🍯", "🍼", "🥛", "☕",
            "🍵", "🧋", "🥤", "🍺", "🍷", "🥂", "🍾"
        )
    ),
    EmojiCategory(
        "Fiesta",
        listOf(
            "🎉", "🎊", "🎈", "🎁", "🎀", "🎂", "🍾", "🥂", "🎇", "🎆",
            "✨", "🪩", "🕯️", "🎭", "🎨", "🎬", "🎤", "🎧", "🎵", "🎶",
            "🥳", "🎯", "🎲", "🎮", "🕹️", "🎰", "🎳", "🏆", "🥇", "🥈",
            "🥉", "🏅", "🎖️", "🌟", "⭐", "💫", "🪄", "🎪", "🎠", "🎡",
            "🎢"
        )
    ),
    EmojiCategory(
        "Símbolos",
        listOf(
            "💯", "✅", "❌", "❓", "❗", "💤", "💢", "💥", "💦", "💨",
            "💫", "💬", "🗯️", "💭", "🔔", "🔕", "📣", "📢", "🔊", "🔈",
            "🔇", "💡", "🔦", "🕯️", "🔥", "❄️", "⭐", "🌟", "✨", "⚡",
            "☄️", "💎", "👑", "🛡️", "⚔️", "🗡️", "🏹", "🪄", "🎩", "🔮",
            "📿", "💊", "🩹", "🧸", "🪁", "🎈"
        )
    )
)

/** Forma ya colocada en el tablero que aún se puede mover/redimensionar. */
private data class PendingShape(
    val shape: ShapeType,
    val rect: Rect,
    val filled: Boolean,
    val segments: Int,
    val color: Color,
    val opacity: Float,
    val width: Float,
    val brush: BrushType,
    val rotation: Float = 0f,
    val emoji: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val selectionColor = MaterialTheme.colorScheme.primary

    var color by remember { mutableStateOf(AppPalette.first()) }
    var brushWidth by remember { mutableFloatStateOf(8f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var tool by remember { mutableStateOf(DrawTool.Brush) }
    var brushType by remember { mutableStateOf(BrushType.Pen) }
    var shapeType by remember { mutableStateOf(ShapeType.Rect) }
    var filled by remember { mutableStateOf(false) }
    var segments by remember { mutableStateOf(6) }
    var selectedEmoji by remember { mutableStateOf(EmojiCategories.first().emojis.first()) }
    var emojiCategoryIndex by remember { mutableStateOf(0) }
    var pendingShape by remember { mutableStateOf<PendingShape?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var renderedContent by remember { mutableStateOf<RenderedContent?>(null) }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var viewOffset by remember { mutableStateOf(Offset.Zero) }
    var viewScale by remember { mutableFloatStateOf(1f) }
    var snapGuideX by remember { mutableStateOf<Float?>(null) }
    var snapGuideY by remember { mutableStateOf<Float?>(null) }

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
        .lastOrNull { it.isTool(StrokeTool.BackgroundColor) }
        ?.colorArgb
        ?.let { Color(it.toInt()) }
        ?: Color.White
    val hasPhoto = drawing.strokes.any { it.isTool(StrokeTool.Background) }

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

    BackHandler(enabled = pendingShape != null) {
        pendingShape = null
        snapGuideX = null
        snapGuideY = null
    }

    val commitColor = color.copy(alpha = opacity).toArgb().toLong() and 0xFFFFFFFFL

    val placeShape: (Offset) -> Unit = { _ ->
        // Se coloca centrada en el área visible, sin teletransportar la vista.
        val defaultSize = minOf(canvasSize.width, canvasSize.height) * 0.4f
        if (defaultSize >= 8f) {
            val half = defaultSize / 2f
            val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            pendingShape = PendingShape(
                shape = shapeType,
                rect = Rect(
                    center.x - half,
                    center.y - half,
                    center.x + half,
                    center.y + half
                ),
                filled = filled,
                segments = if (shapeType.needsSegments) segments else 0,
                color = color,
                opacity = opacity,
                width = brushWidth * density,
                brush = brushType
            )
        }
    }

    val placeEmoji: (Offset) -> Unit = { _ ->
        // Se coloca centrado en el área visible, sin teletransportar la vista.
        val defaultSize = minOf(canvasSize.width, canvasSize.height) * 0.3f
        if (defaultSize >= 8f) {
            val half = defaultSize / 2f
            val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            pendingShape = PendingShape(
                shape = ShapeType.Rect,
                rect = Rect(
                    center.x - half,
                    center.y - half,
                    center.x + half,
                    center.y + half
                ),
                filled = false,
                segments = 0,
                color = color,
                opacity = opacity,
                width = 0f,
                brush = brushType,
                emoji = selectedEmoji
            )
        }
    }

    val commitPendingShape: () -> Unit = {
        val pending = pendingShape
        if (pending != null) {
            val first = toSource(pending.rect.topLeft)
            val last = toSource(pending.rect.bottomRight)
            val anchors = listOf(
                DrawPoint(first.x, first.y),
                DrawPoint(last.x, last.y)
            )
            val emoji = pending.emoji
            if (emoji != null) {
                vm.commitStroke(
                    DrawStroke(
                        points = anchors,
                        colorArgb = 0xFF000000L,
                        width = 0f,
                        tool = StrokeTool.Emoji.key,
                        emoji = emoji,
                        rotation = pending.rotation
                    ),
                    canvasSize.width,
                    canvasSize.height
                )
            } else {
                vm.commitStroke(
                    DrawStroke(
                        points = anchors,
                        colorArgb = pending.color
                            .copy(alpha = pending.opacity)
                            .toArgb()
                            .toLong() and 0xFFFFFFFFL,
                        width = pending.width,
                        tool = StrokeTool.Shape.key,
                        brush = pending.brush.key,
                        shape = pending.shape.key,
                        filled = pending.filled && pending.shape.closed,
                        segments = if (pending.shape.needsSegments) pending.segments else 0,
                        rotation = pending.rotation
                    ),
                    canvasSize.width,
                    canvasSize.height
                )
            }
            pendingShape = null
            snapGuideX = null
            snapGuideY = null
        }
    }

    val commitFill: (Offset) -> Unit = { offset ->
        val point = toSource(offset)
        vm.commitStroke(
            DrawStroke(
                points = listOf(DrawPoint(point.x, point.y)),
                colorArgb = commitColor,
                width = 0f,
                tool = StrokeTool.Fill.key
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
                    when {
                        pendingShape != null -> {
                            pendingShape = null
                            snapGuideX = null
                            snapGuideY = null
                        }
                        isPlacingPhoto -> if (!isSavingPhoto) cancelPhotoPlacement()
                        else -> {
                            vm.saveNow()
                            onBack()
                        }
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(
                text = when {
                    isPlacingPhoto -> "Colocar imagen"
                    pendingShape != null ->
                        if (pendingShape?.emoji != null) "Colocar emoji" else "Colocar forma"
                    else -> "Dibujo"
                },
                style = MaterialTheme.typography.titleMedium
            )
            if (isPlacingPhoto || pendingShape != null) {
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
                    .pointerInput(isPlacingPhoto, tool, pendingShape != null, color, brushWidth, opacity) {
                    if (isPlacingPhoto) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            photoOffset += pan
                            photoScale = (photoScale * zoom).coerceIn(0.25f, 3f)
                        }
                    } else if (pendingShape != null) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val grabbed = pendingShape?.let {
                                hitTestHandle(it, down.position, 20f * density)
                            }
                            down.consume()

                            var lastCount = 0
                            var prevCentroid = Offset.Zero
                            var prevSpan = 0f
                            var prevAngle = 0f

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                val current = pendingShape ?: break

                                if (pressed.size >= 2) {
                                    var centroid = Offset.Zero
                                    var span = 0f
                                    var angleSum = 0f
                                    for (change in pressed) {
                                        centroid += change.position
                                    }
                                    centroid = centroid / pressed.size.toFloat()
                                    for (change in pressed) {
                                        val vector = change.position - centroid
                                        span += vector.getDistance()
                                        angleSum += atan2(vector.y, vector.x)
                                    }
                                    span /= pressed.size.toFloat()
                                    val angle = angleSum / pressed.size.toFloat()

                                    if (lastCount < 2) {
                                        prevCentroid = centroid
                                        prevSpan = span
                                        prevAngle = angle
                                    } else {
                                        val zoom = if (prevSpan > 0f) {
                                            (span / prevSpan).coerceIn(0.5f, 2f)
                                        } else {
                                            1f
                                        }
                                        val pan = centroid - prevCentroid
                                        var deltaDeg = Math.toDegrees(
                                            (angle - prevAngle).toDouble()
                                        ).toFloat()
                                        deltaDeg = ((deltaDeg % 360f) + 540f) % 360f - 180f
                                        val halfW = (current.rect.width / 2f * zoom)
                                            .coerceAtLeast(12f * density)
                                        val halfH = (current.rect.height / 2f * zoom)
                                            .coerceAtLeast(12f * density)
                                        val center = current.rect.center + pan
                                        pendingShape = current.copy(
                                            rect = Rect(
                                                center.x - halfW,
                                                center.y - halfH,
                                                center.x + halfW,
                                                center.y + halfH
                                            ),
                                            rotation = current.rotation + deltaDeg
                                        )
                                        prevCentroid = centroid
                                        prevSpan = span
                                        prevAngle = angle
                                    }
                                    lastCount = 2
                                    pressed.forEach { it.consume() }
                                } else {
                                    val change = pressed.first()
                                    val delta = change.position - change.previousPosition
                                    if (grabbed != null) {
                                        pendingShape = resizeShape(
                                            current,
                                            grabbed,
                                            delta,
                                            12f * density
                                        )
                                        snapGuideX = null
                                        snapGuideY = null
                                    } else {
                                        val moved = current.copy(
                                            rect = current.rect.translate(delta)
                                        )
                                        val (snapped, guideX, guideY) = snapPendingShape(
                                            moved,
                                            canvasSize.width.toFloat(),
                                            canvasSize.height.toFloat(),
                                            10f * density
                                        )
                                        pendingShape = snapped
                                        snapGuideX = guideX
                                        snapGuideY = guideY
                                    }
                                    lastCount = 1
                                    change.consume()
                                }
                            }
                        }
                    } else {
                    when (tool) {
                        DrawTool.Fill -> detectTapGestures { offset ->
                            commitFill(offset)
                        }

                        DrawTool.Eyedropper -> detectTapGestures { offset ->
                            sampleColor(offset)
                        }

                        DrawTool.Shape -> detectTapGestures { offset ->
                            placeShape(offset)
                        }

                        DrawTool.Emoji -> detectTapGestures { offset ->
                            placeEmoji(offset)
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
                                                tool = tool.key,
                                                brush = if (tool == DrawTool.Brush) {
                                                    brushType.key
                                                } else {
                                                    BrushType.Pen.key
                                                },
                                                shape = if (tool == DrawTool.Shape) shapeType.key else "",
                                                filled = tool == DrawTool.Shape && filled,
                                                segments = if (tool == DrawTool.Shape && shapeType.needsSegments) {
                                                    segments
                                                } else {
                                                    0
                                                }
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

                    pendingShape?.let { pending ->
                        rotate(pending.rotation, pivot = pending.rect.center) {
                            val emojiGlyph = pending.emoji
                            if (emojiGlyph != null) {
                                drawIntoCanvas { native ->
                                    drawEmojiGlyph(
                                        canvas = native.nativeCanvas,
                                        emoji = emojiGlyph,
                                        left = pending.rect.left,
                                        top = pending.rect.top,
                                        right = pending.rect.right,
                                        bottom = pending.rect.bottom,
                                        rotation = 0f
                                    )
                                }
                            } else {
                                val shapePath = shapeComposePath(
                                    pending.shape,
                                    pending.rect.topLeft,
                                    pending.rect.bottomRight,
                                    pending.segments
                                )
                                if (pending.filled && pending.shape.closed) {
                                    drawPath(
                                        path = shapePath,
                                        color = pending.color.copy(alpha = pending.opacity)
                                    )
                                } else {
                                    val cap = pending.brush.spec.cap.toComposeCap()
                                    val join = pending.brush.spec.join.toComposeJoin()
                                    val widthPx = pending.width * fitScale * viewScale
                                    for (pass in pending.brush.spec.passes) {
                                        val strokeColor = pending.color.copy(
                                            alpha = pending.opacity * pass.alphaScale
                                        )
                                        val passWidth = widthPx * pass.widthScale
                                        val dashEffect = if (pass.dashOn > 0f) {
                                            PathEffect.dashPathEffect(
                                                floatArrayOf(
                                                    widthPx * pass.dashOn,
                                                    widthPx * pass.dashOff
                                                ),
                                                0f
                                            )
                                        } else {
                                            null
                                        }
                                        drawPath(
                                            path = shapePath,
                                            color = strokeColor,
                                            style = StrokeStyle(
                                                width = passWidth,
                                                cap = cap,
                                                join = join,
                                                pathEffect = dashEffect
                                            )
                                        )
                                    }
                                }
                            }
                            drawRect(
                                color = selectionColor.copy(alpha = 0.8f),
                                topLeft = pending.rect.topLeft,
                                size = pending.rect.size,
                                style = StrokeStyle(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(8f, 6f),
                                        0f
                                    )
                                )
                            )
                            val handleRadius = 4.5.dp.toPx()
                            val corners = listOf(
                                pending.rect.topLeft,
                                pending.rect.topRight,
                                pending.rect.bottomLeft,
                                pending.rect.bottomRight
                            )
                            for (corner in corners) {
                                drawCircle(Color.White, handleRadius, corner)
                                drawCircle(
                                    color = selectionColor,
                                    radius = handleRadius,
                                    center = corner,
                                    style = StrokeStyle(width = 1.5.dp.toPx())
                                )
                            }
                        }
                    }

                    // Guías de alineación (solo mientras se arrastra el objeto).
                    snapGuideX?.let { guideX ->
                        drawLine(
                            color = selectionColor.copy(alpha = 0.7f),
                            start = Offset(guideX, 0f),
                            end = Offset(guideX, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    snapGuideY?.let { guideY ->
                        drawLine(
                            color = selectionColor.copy(alpha = 0.7f),
                            start = Offset(0f, guideY),
                            end = Offset(size.width, guideY),
                            strokeWidth = 1.dp.toPx()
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
                    val isEraser = tool == DrawTool.Eraser
                    val isShape = tool == DrawTool.Shape
                    val baseColor = if (isEraser) backgroundColor else color
                    val widthPx =
                        (if (isEraser) brushWidth * 3f else brushWidth) *
                            density * fitScale * viewScale
                    val activeBrush = if (isEraser || isShape) BrushType.Pen else brushType

                    val targetPath: Path? = if (isShape) {
                        if (currentPoints.size >= 2) {
                            shapeComposePath(
                                shapeType,
                                currentPoints[0],
                                currentPoints[1],
                                segments
                            )
                        } else {
                            null
                        }
                    } else {
                        Path().apply {
                            moveTo(currentPoints[0].x, currentPoints[0].y)
                            for (index in 1 until currentPoints.size) {
                                lineTo(currentPoints[index].x, currentPoints[index].y)
                            }
                        }
                    }

                    if (targetPath != null) {
                        if (isShape && shapeType.closed && filled) {
                            drawPath(targetPath, color = baseColor.copy(alpha = opacity))
                        } else {
                            val cap = activeBrush.spec.cap.toComposeCap()
                            val join = activeBrush.spec.join.toComposeJoin()
                            for (pass in activeBrush.spec.passes) {
                                val strokeColor = if (isEraser) {
                                    baseColor
                                } else {
                                    baseColor.copy(alpha = opacity * pass.alphaScale)
                                }
                                val passWidth = widthPx * pass.widthScale
                                val dashEffect = if (pass.dashOn > 0f) {
                                    PathEffect.dashPathEffect(
                                        floatArrayOf(widthPx * pass.dashOn, widthPx * pass.dashOff),
                                        0f
                                    )
                                } else {
                                    null
                                }
                                drawPath(
                                    path = targetPath,
                                    color = strokeColor,
                                    style = StrokeStyle(
                                        width = passWidth,
                                        cap = cap,
                                        join = join,
                                        pathEffect = dashEffect
                                    )
                                )
                            }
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
            if (pendingShape != null) {
                Text(
                    text = "Arrastra: mover · Esquinas: tamaño · Pellizca: girar",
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

            if (tool == DrawTool.Brush) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BrushType.entries.forEach { candidate ->
                        BrushButton(
                            brush = candidate,
                            color = color,
                            selected = brushType == candidate,
                            onClick = { brushType = candidate }
                        )
                    }
                }
            }

            if (tool == DrawTool.Shape) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShapeType.entries.forEach { candidate ->
                        ShapeButton(
                            shape = candidate,
                            selected = shapeType == candidate,
                            onClick = { shapeType = candidate }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FillToggle(
                        filled = filled,
                        enabled = shapeType.closed,
                        onFillChange = { filled = it }
                    )
                    if (shapeType.needsSegments) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (shapeType == ShapeType.Star) "Puntas" else "Lados",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = segments.toFloat(),
                            onValueChange = { segments = it.roundToInt() },
                            valueRange = 3f..12f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        )
                        Text(
                            text = segments.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!filled) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BrushType.entries.forEach { candidate ->
                            BrushButton(
                                brush = candidate,
                                color = color,
                                selected = brushType == candidate,
                                onClick = { brushType = candidate }
                            )
                        }
                    }
                }
            }

            if (tool == DrawTool.Emoji) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmojiCategories.forEachIndexed { index, category ->
                        CategoryChip(
                            label = category.label,
                            selected = emojiCategoryIndex == index,
                            onClick = { emojiCategoryIndex = index }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                val visibleEmojis = EmojiCategories[emojiCategoryIndex].emojis
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 42.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(visibleEmojis.size) { index ->
                        val emoji = visibleEmojis[index]
                        EmojiButton(
                            emoji = emoji,
                            selected = selectedEmoji == emoji,
                            onClick = { selectedEmoji = emoji }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Toca el lienzo para colocar $selectedEmoji",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

        if (pendingShape != null) {
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(enabled = true, onClick = {})
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NudgeRow(
                    onNudge = { dx, dy ->
                        pendingShape = pendingShape?.let { shape ->
                            shape.copy(rect = shape.rect.translate(dx, dy))
                        }
                        snapGuideX = null
                        snapGuideY = null
                    },
                    onCenter = {
                        pendingShape = pendingShape?.let { shape ->
                            val center = shape.rect.center
                            shape.copy(
                                rect = shape.rect.translate(
                                    canvasSize.width / 2f - center.x,
                                    canvasSize.height / 2f - center.y
                                )
                            )
                        }
                        snapGuideX = null
                        snapGuideY = null
                    }
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pendingShape = null
                            snapGuideX = null
                            snapGuideY = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = commitPendingShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Colocar")
                    }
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
private fun NudgeRow(
    onNudge: (Float, Float) -> Unit,
    onCenter: () -> Unit
) {
    val step = with(LocalDensity.current) { 1.dp.toPx() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(onClick = { onNudge(-step, 0f) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mover a la izquierda")
        }
        IconButton(onClick = { onNudge(0f, -step) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Mover arriba")
        }
        IconButton(onClick = { onNudge(0f, step) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Mover abajo")
        }
        IconButton(onClick = { onNudge(step, 0f) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mover a la derecha")
        }
        TextButton(onClick = onCenter) {
            Text("Centrar")
        }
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

@Composable
private fun BrushButton(
    brush: BrushType,
    color: Color,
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
            .width(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrushThumbnail(
            brush = brush,
            color = content,
            modifier = Modifier.size(width = 34.dp, height = 16.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = brush.label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun BrushThumbnail(
    brush: BrushType,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val y = size.height / 2f
        val baseWidth = size.height * 0.55f
        for (pass in brush.spec.passes) {
            // Se intensifica la opacidad para que el estilo se aprecie en la miniatura.
            val passColor = color.copy(alpha = (pass.alphaScale * 3f).coerceIn(0.35f, 1f))
            val passWidth = (baseWidth * pass.widthScale).coerceIn(1f, size.height)
            val dash = if (pass.dashOn > 0f) {
                PathEffect.dashPathEffect(
                    floatArrayOf(baseWidth * pass.dashOn, baseWidth * pass.dashOff),
                    0f
                )
            } else {
                null
            }
            drawLine(
                color = passColor,
                start = Offset(2f, y),
                end = Offset(size.width - 2f, y),
                strokeWidth = passWidth,
                cap = brush.spec.cap.toComposeCap(),
                pathEffect = dash
            )
        }
    }
}

private fun Cap.toComposeCap(): StrokeCap = when (this) {
    Cap.Round -> StrokeCap.Round
    Cap.Square -> StrokeCap.Square
    Cap.Butt -> StrokeCap.Butt
}

private fun Join.toComposeJoin(): StrokeJoin = when (this) {
    Join.Round -> StrokeJoin.Round
    Join.Bevel -> StrokeJoin.Bevel
    Join.Miter -> StrokeJoin.Miter
}

@Composable
private fun ShapeButton(
    shape: ShapeType,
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
            .width(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ShapeThumbnail(
            shape = shape,
            color = content,
            modifier = Modifier.size(width = 30.dp, height = 20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = shape.label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun ShapeThumbnail(
    shape: ShapeType,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val pad = size.minDimension * 0.16f
        val a = Offset(pad, pad)
        val b = Offset(size.width - pad, size.height - pad)
        val segments = if (shape.needsSegments) 5 else 0
        val outline = shape.outline(DrawPoint(a.x, a.y), DrawPoint(b.x, b.y), segments)
        if (outline.isEmpty()) return@Canvas
        val path = Path().apply {
            moveTo(outline[0].x, outline[0].y)
            for (i in 1 until outline.size) {
                lineTo(outline[i].x, outline[i].y)
            }
            if (shape.closed) close()
        }
        drawPath(
            path = path,
            color = color,
            style = StrokeStyle(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun EmojiButton(
    emoji: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = emoji, fontSize = 22.sp)
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = content,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun FillToggle(
    filled: Boolean,
    enabled: Boolean,
    onFillChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        FillSegment("Contorno", !filled, enabled) { onFillChange(false) }
        FillSegment("Relleno", filled, enabled) { onFillChange(true) }
    }
}

@Composable
private fun FillSegment(
    label: String,
    selected: Boolean,
    enabled: Boolean,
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
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = if (enabled) {
            content
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        },
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

private fun shapeComposePath(
    shape: ShapeType,
    a: Offset,
    b: Offset,
    segments: Int
): Path {
    val outline = shape.outline(DrawPoint(a.x, a.y), DrawPoint(b.x, b.y), segments)
    return Path().apply {
        val first = outline.firstOrNull() ?: return@apply
        moveTo(first.x, first.y)
        for (i in 1 until outline.size) {
            lineTo(outline[i].x, outline[i].y)
        }
        if (shape.closed) close()
    }
}

/** Gira un vector [v] [degrees] grados alrededor del origen. */
private fun rotateVector(v: Offset, degrees: Float): Offset {
    if (degrees == 0f) return v
    val radians = Math.toRadians(degrees.toDouble())
    val cosA = cos(radians).toFloat()
    val sinA = sin(radians).toFloat()
    return Offset(v.x * cosA - v.y * sinA, v.x * sinA + v.y * cosA)
}

/**
 * Ajusta el centro de [shape] al centro del tablero o a sus tercios cuando está
 * a menos de [threshold] píxeles. Devuelve la forma y las guías activas (x, y).
 */
private fun snapPendingShape(
    shape: PendingShape,
    boardWidth: Float,
    boardHeight: Float,
    threshold: Float
): Triple<PendingShape, Float?, Float?> {
    val center = shape.rect.center
    val snap = computeCenterSnap(center.x, center.y, boardWidth, boardHeight, threshold)
    val rect = if (snap.dx != 0f || snap.dy != 0f) {
        shape.rect.translate(snap.dx, snap.dy)
    } else {
        shape.rect
    }
    return Triple(shape.copy(rect = rect), snap.guideX, snap.guideY)
}

/** Devuelve la esquina (sx, sy) tocada, o null si [position] no está sobre un tirador. */
private fun hitTestHandle(
    shape: PendingShape,
    position: Offset,
    radius: Float
): Pair<Float, Float>? {
    val center = shape.rect.center
    val halfW = shape.rect.width / 2f
    val halfH = shape.rect.height / 2f
    val corners = listOf(
        Pair(-1f, -1f),
        Pair(1f, -1f),
        Pair(-1f, 1f),
        Pair(1f, 1f)
    )
    for (corner in corners) {
        val local = Offset(corner.first * halfW, corner.second * halfH)
        val screen = center + rotateVector(local, shape.rotation)
        if ((position - screen).getDistance() <= radius) return corner
    }
    return null
}

/**
 * Redimensiona la forma arrastrando la esquina [handle] por [screenDelta].
 * La esquina opuesta permanece fija, como en Paint.
 */
private fun resizeShape(
    shape: PendingShape,
    handle: Pair<Float, Float>,
    screenDelta: Offset,
    minHalf: Float
): PendingShape {
    val sx = handle.first
    val sy = handle.second
    val deltaLocal = rotateVector(screenDelta, -shape.rotation)
    val oldHalfW = shape.rect.width / 2f
    val oldHalfH = shape.rect.height / 2f
    val newHalfW = (oldHalfW + sx * deltaLocal.x / 2f).coerceAtLeast(minHalf)
    val newHalfH = (oldHalfH + sy * deltaLocal.y / 2f).coerceAtLeast(minHalf)

    val oppositeLocal = Offset(-sx * oldHalfW, -sy * oldHalfH)
    val oppositeScreen = shape.rect.center + rotateVector(oppositeLocal, shape.rotation)
    val newCenter = oppositeScreen + rotateVector(
        Offset(sx * newHalfW, sy * newHalfH),
        shape.rotation
    )

    return shape.copy(
        rect = Rect(
            newCenter.x - newHalfW,
            newCenter.y - newHalfH,
            newCenter.x + newHalfW,
            newCenter.y + newHalfH
        )
    )
}
