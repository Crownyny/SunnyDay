package com.apppao.couplecanvas.ui

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixOff
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.data.PhotoLoader
import com.apppao.couplecanvas.data.RenderedContent
import com.apppao.couplecanvas.data.drawEmojiGlyph
import com.apppao.couplecanvas.model.BrushType
import com.apppao.couplecanvas.model.Cap
import com.apppao.couplecanvas.model.DRAWABLE_MARGIN_PAGES
import com.apppao.couplecanvas.model.DrawPoint
import com.apppao.couplecanvas.model.Join
import com.apppao.couplecanvas.model.ShapeType
import com.apppao.couplecanvas.model.Stroke as DrawStroke
import com.apppao.couplecanvas.model.StrokeTool
import com.apppao.couplecanvas.model.isTool
import com.apppao.couplecanvas.model.outline
import com.apppao.couplecanvas.sync.RealtimePolicy
import com.apppao.couplecanvas.sync.SyncStatus
import com.apppao.couplecanvas.sync.ViewportRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

/** Acción activa mientras se manipula una forma pendiente. */
private enum class PendingGesture { Move, Resize, Rotate, PanCanvas, None }

/** Acción activa mientras se coloca una foto. */
private enum class PhotoGesture { Move, PanCanvas, None }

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
    var showColorPicker by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var viewOffset by remember {
        mutableStateOf(Offset(vm.canvasViewOffsetX, vm.canvasViewOffsetY))
    }
    var viewScale by remember { mutableFloatStateOf(vm.canvasViewScale.coerceIn(0.25f, 5f)) }
    var lastCanvasSize by remember { mutableStateOf(IntSize.Zero) }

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
    var allowOfflineDrawing by remember { mutableStateOf(false) }
    val historyReady = vm.roomCode == null || vm.historyReady ||
        (allowOfflineDrawing && !vm.persistenceAvailable)

    LaunchedEffect(vm.roomCode) { allowOfflineDrawing = false }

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

    // Mantiene la vista dentro del área que el render garantiza. Si se puede
    // alejar más de esa área, el trazo acabaría fuera del bitmap y se perdería.
    val clampView: (CanvasTransform) -> CanvasTransform = { transform ->
        val boardWidth = canvasSize.width.toFloat()
        val boardHeight = canvasSize.height.toFloat()
        val pageWidth = if (vm.drawing.canvasWidth > 0) {
            vm.drawing.canvasWidth.toFloat()
        } else {
            boardWidth
        }
        val pageHeight = if (vm.drawing.canvasHeight > 0) {
            vm.drawing.canvasHeight.toFloat()
        } else {
            boardHeight
        }
        if (pageWidth > 0f && pageHeight > 0f && boardWidth > 0f && boardHeight > 0f) {
            val pageFit = min(boardWidth / pageWidth, boardHeight / pageHeight)
            val pageOffset = Offset(
                (boardWidth - pageWidth * pageFit) / 2f,
                (boardHeight - pageHeight * pageFit) / 2f
            )
            val safe = Rect(
                -DRAWABLE_MARGIN_PAGES * pageWidth,
                -DRAWABLE_MARGIN_PAGES * pageHeight,
                (1f + DRAWABLE_MARGIN_PAGES) * pageWidth,
                (1f + DRAWABLE_MARGIN_PAGES) * pageHeight
            )
            CanvasTransform(
                offset = clampViewToSafeArea(
                    viewOffset = transform.offset,
                    viewScale = transform.scale,
                    fitOffset = pageOffset,
                    fitScale = pageFit,
                    boardWidth = boardWidth,
                    boardHeight = boardHeight,
                    safe = safe
                ),
                scale = transform.scale
            )
        } else {
            transform
        }
    }

    LaunchedEffect(drawing, sourceWidth, sourceHeight) {
        if (sourceWidth > 0 && sourceHeight > 0) {
            renderedContent = withContext(Dispatchers.Default) {
                vm.renderContent(
                    drawing,
                    pageWidth = sourceWidth,
                    pageHeight = sourceHeight
                )
            }
        }
    }

    // Al entrar en colocación se oculta la barra y el tablero cambia de tamaño.
    // Si hay un objeto pendiente, se reescala para que no salte de posición.
    LaunchedEffect(canvasSize) {
        val previous = lastCanvasSize
        if (previous.width > 8 && previous.height > 8 &&
            (previous.width != canvasSize.width || previous.height != canvasSize.height)
        ) {
            val sx = canvasSize.width / previous.width.toFloat()
            val sy = canvasSize.height / previous.height.toFloat()
            pendingShape = pendingShape?.let { shape ->
                shape.copy(rect = scaleRectToCanvas(shape.rect, previous, canvasSize))
            }
            viewOffset = Offset(viewOffset.x * sx, viewOffset.y * sy)
        }
        viewOffset = clampView(CanvasTransform(viewOffset, viewScale)).offset
        lastCanvasSize = canvasSize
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

    // Comparte el encuadre visible con la otra persona (solo si hay sala).
    LaunchedEffect(canvasSize, drawing) {
        if (vm.roomCode == null || canvasSize.width <= 8 || canvasSize.height <= 8) {
            return@LaunchedEffect
        }
        var lastOffset = Offset.Unspecified
        var lastScale = -1f
        var lastSentAt = 0L
        while (true) {
            val offset = viewOffset
            val scale = viewScale
            val changed = offset != lastOffset || scale != lastScale
            val now = System.currentTimeMillis()
            if (RealtimePolicy.shouldSendViewport(changed, now, lastSentAt)) {
                lastOffset = offset
                lastScale = scale
                lastSentAt = now
                val topLeft = toSource(Offset(0f, 0f))
                val bottomRight = toSource(
                    Offset(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                )
                val frac = viewportFractions(
                    topLeftSource = topLeft,
                    bottomRightSource = bottomRight,
                    sourceWidth = sourceWidth.toFloat(),
                    sourceHeight = sourceHeight.toFloat()
                )
                vm.sendViewport(ViewportRect(frac.left, frac.top, frac.right, frac.bottom))
            }
            delay(160)
        }
    }

    // Último encuadre conocido de la otra persona. Se mantiene aunque deje de
    // enviarlo (solo se limpia al cambiar de sala); si es antiguo se atenúa.
    val peerViewport = vm.peerViewport
    val peerViewportColor = Color(0xFF2F80ED)
    val peerViewportFresh = vm.peerViewportAt > 0 &&
        System.currentTimeMillis() - vm.peerViewportAt < 10_000L
    val peerViewportScreen: Rect? = peerViewport?.let { vp ->
        val left = vp.left * sourceWidth
        val top = vp.top * sourceHeight
        val right = vp.right * sourceWidth
        val bottom = vp.bottom * sourceHeight
        val topLeft = Offset(
            viewOffset.x + (fitOffsetX + left * fitScale) * viewScale,
            viewOffset.y + (fitOffsetY + top * fitScale) * viewScale
        )
        val bottomRight = Offset(
            viewOffset.x + (fitOffsetX + right * fitScale) * viewScale,
            viewOffset.y + (fitOffsetY + bottom * fitScale) * viewScale
        )
        Rect(
            left = minOf(topLeft.x, bottomRight.x),
            top = minOf(topLeft.y, bottomRight.y),
            right = maxOf(topLeft.x, bottomRight.x),
            bottom = maxOf(topLeft.y, bottomRight.y)
        )
    }

    val saveResult: (Boolean) -> Unit = { ok ->
        Toast.makeText(
            context,
            if (ok) "Guardado en la galería" else "No se pudo guardar",
            Toast.LENGTH_SHORT
        ).show()
    }

    val timeLapseResult: (Boolean) -> Unit = { ok ->
        Toast.makeText(
            context,
            if (ok) "Time-lapse guardado en Películas/SunnyDay"
            else "No se pudo crear el vídeo",
            Toast.LENGTH_SHORT
        ).show()
    }

    val runWithStoragePermission = rememberStoragePermissionRunner()

    val saveToGallery: () -> Unit = {
        runWithStoragePermission { vm.saveToGallery(saveResult) }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    when {
                        pendingShape != null -> pendingShape = null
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
                if (peerViewportScreen != null) {
                    TextButton(onClick = {
                        val vp = vm.peerViewport
                        if (vp != null) {
                            val sourceRect = Rect(
                                vp.left * sourceWidth,
                                vp.top * sourceHeight,
                                vp.right * sourceWidth,
                                vp.bottom * sourceHeight
                            )
                            val focus = clampView(
                                focusOnSourceRect(
                                    sourceRect = sourceRect,
                                    fitOffset = Offset(fitOffsetX, fitOffsetY),
                                    fitScale = fitScale,
                                    boardSize = canvasSize
                                )
                            )
                            viewOffset = focus.offset
                            viewScale = focus.scale
                        }
                    }) {
                        Icon(
                            Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(vm.peerLabel)
                    }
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
                .background(CanvasDesk)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val boardAspect = 3f / 4f
            val boardWidth = boardWidthIn(maxWidth.value, maxHeight.value, boardAspect).dp
            val boardHeight = boardWidth / boardAspect
            val pageShape = RoundedCornerShape(20.dp)

            Box(
                modifier = Modifier
                    .width(boardWidth)
                    .height(boardHeight)
                    .shadow(6.dp, pageShape)
                    .clip(pageShape)
                    .background(backgroundColor)
                    .border(1.dp, CanvasPageBorder, pageShape)
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(
                        isPlacingPhoto,
                        tool,
                        pendingShape != null,
                        color,
                        brushWidth,
                        opacity,
                        historyReady
                    ) {
                        if (!historyReady) return@pointerInput
                        if (isPlacingPhoto) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val image = pendingPhotoImage
                                var mode = if (
                                    image != null &&
                                    photoContains(
                                        canvasSize,
                                        image,
                                        photoOffset,
                                        photoScale,
                                        down.position
                                    )
                                ) {
                                    PhotoGesture.Move
                                } else {
                                    PhotoGesture.PanCanvas
                                }
                                var lastCentroid = Offset.Zero
                                var lastSpan = 0f
                                var lastCount = 0
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        // Dos dedos: escalar y mover la foto.
                                        val centroid = centroidOf(pressed)
                                        val span = averageSpan(pressed, centroid)
                                        if (shouldApplyPanZoom(lastCount, pressed.size)) {
                                            photoOffset += centroid - lastCentroid
                                            photoScale = (photoScale *
                                                relativeZoom(lastSpan, span))
                                                .coerceIn(0.25f, 3f)
                                        }
                                        lastCentroid = centroid
                                        lastSpan = span
                                        lastCount = pressed.size
                                        mode = PhotoGesture.None
                                    } else {
                                        val change = pressed.first()
                                        val delta = change.position - change.previousPosition
                                        when (mode) {
                                            PhotoGesture.Move -> photoOffset += delta
                                            PhotoGesture.PanCanvas -> {
                                                viewOffset = clampView(
                                                    CanvasTransform(viewOffset + delta, viewScale)
                                                ).offset
                                            }
                                            PhotoGesture.None -> Unit
                                        }
                                        lastCount = 1
                                    }
                                    pressed.forEach { it.consume() }
                                }
                            }
                            return@pointerInput
                        }

                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()

                            val pendingAtDown = pendingShape
                            if (pendingAtDown != null) {
                                // --- Forma/emoji pendiente: 1 dedo mueve, escala o gira ---
                                val grabbed = hitTestHandle(
                                    pendingAtDown,
                                    down.position,
                                    20f * density
                                )
                                val rotateHandle = rotateHandleCenter(
                                    pendingAtDown,
                                    28f * density
                                )
                                var mode = when {
                                    grabbed != null -> PendingGesture.Resize
                                    (down.position - rotateHandle)
                                        .getDistance() <= 24f * density -> PendingGesture.Rotate
                                    containsPoint(pendingAtDown, down.position) ->
                                        PendingGesture.Move
                                    else -> PendingGesture.PanCanvas
                                }
                                val startAngle = atan2(
                                    down.position.y - pendingAtDown.rect.center.y,
                                    down.position.x - pendingAtDown.rect.center.x
                                )
                                val startRotation = pendingAtDown.rotation
                                var lastCentroid = Offset.Zero
                                var lastSpan = 0f
                                var lastCount = 0

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    val current = pendingShape ?: break

                                    if (pressed.size >= 2) {
                                        // Dos dedos: zoom/paneo del lienzo.
                                        val centroid = centroidOf(pressed)
                                        val span = averageSpan(pressed, centroid)
                                        if (shouldApplyPanZoom(lastCount, pressed.size)) {
                                            val zoom = relativeZoom(lastSpan, span)
                                            val pan = centroid - lastCentroid
                                            val t = applyPanZoom(
                                                viewOffset, viewScale, centroid, pan, zoom
                                            )
                                            val clamped = clampView(t)
                                            viewOffset = clamped.offset
                                            viewScale = clamped.scale
                                        }
                                        lastCentroid = centroid
                                        lastSpan = span
                                        lastCount = pressed.size
                                        mode = PendingGesture.None
                                    } else {
                                        val change = pressed.first()
                                        val delta = change.position - change.previousPosition
                                        when (mode) {
                                            PendingGesture.Resize -> grabbed?.let { handle ->
                                                pendingShape = resizeShape(
                                                    current, handle, delta, 12f * density
                                                )
                                            }
                                            PendingGesture.Rotate -> {
                                                val angle = atan2(
                                                    change.position.y - current.rect.center.y,
                                                    change.position.x - current.rect.center.x
                                                )
                                                var deltaDeg = Math.toDegrees(
                                                    (angle - startAngle).toDouble()
                                                ).toFloat()
                                                deltaDeg =
                                                    ((deltaDeg % 360f) + 540f) % 360f - 180f
                                                pendingShape = current.copy(
                                                    rotation = startRotation + deltaDeg
                                                )
                                            }
                                            PendingGesture.Move -> {
                                                pendingShape = current.copy(
                                                    rect = current.rect.translate(delta)
                                                )
                                            }
                                            PendingGesture.PanCanvas -> {
                                                viewOffset = clampView(
                                                    CanvasTransform(viewOffset + delta, viewScale)
                                                ).offset
                                            }
                                            PendingGesture.None -> Unit
                                        }
                                        lastCount = 1
                                    }
                                    pressed.forEach { it.consume() }
                                }
                            } else if (tool == DrawTool.Move) {
                                // --- Mover: 1 dedo panea, 2 dedos zoom+paneo ---
                                var lastCentroid = Offset.Zero
                                var lastSpan = 0f
                                var lastCount = 0
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    val centroid = centroidOf(pressed)
                                    val span = averageSpan(pressed, centroid)
                                    if (shouldApplyPanZoom(lastCount, pressed.size)) {
                                        val zoom = relativeZoom(lastSpan, span)
                                        val pan = centroid - lastCentroid
                                        val t = applyPanZoom(
                                            viewOffset, viewScale, centroid, pan, zoom
                                        )
                                        val clamped = clampView(t)
                                        viewOffset = clamped.offset
                                        viewScale = clamped.scale
                                    }
                                    lastCentroid = centroid
                                    lastSpan = span
                                    lastCount = pressed.size
                                    pressed.forEach { it.consume() }
                                }
                            } else if (isTapTool(tool)) {
                                // --- Rellenar/Pipeta/Forma/Emoji: toque; 2 dedos zoom ---
                                var lastCentroid = Offset.Zero
                                var lastSpan = 0f
                                var lastCount = 0
                                var twoFingers = false
                                var moved = false
                                var finalPosition = down.position
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        twoFingers = true
                                        val centroid = centroidOf(pressed)
                                        val span = averageSpan(pressed, centroid)
                                        if (shouldApplyPanZoom(lastCount, pressed.size)) {
                                            val zoom = relativeZoom(lastSpan, span)
                                            val pan = centroid - lastCentroid
                                            val t = applyPanZoom(
                                                viewOffset, viewScale, centroid, pan, zoom
                                            )
                                            val clamped = clampView(t)
                                            viewOffset = clamped.offset
                                            viewScale = clamped.scale
                                        }
                                        lastCentroid = centroid
                                        lastSpan = span
                                        lastCount = pressed.size
                                    } else {
                                        val change = pressed.first()
                                        finalPosition = change.position
                                        if ((change.position - down.position)
                                                .getDistance() > 12f * density
                                        ) {
                                            moved = true
                                        }
                                        lastCount = 1
                                    }
                                    pressed.forEach { it.consume() }
                                }
                                if (!twoFingers && !moved) {
                                    when (tool) {
                                        DrawTool.Fill -> commitFill(finalPosition)
                                        DrawTool.Eyedropper -> sampleColor(finalPosition)
                                        DrawTool.Shape -> placeShape(finalPosition)
                                        DrawTool.Emoji -> placeEmoji(finalPosition)
                                        else -> Unit
                                    }
                                }
                            } else {
                                // --- Trazo libre (pincel/borrador) ---
                                currentPoints.clear()
                                var hasMoved = false
                                var cancelled = false
                                var lastCentroid = Offset.Zero
                                var lastSpan = 0f
                                var lastCount = 0
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        // Segundo dedo: se cancela el trazo y se navega.
                                        cancelled = true
                                        currentPoints.clear()
                                        val centroid = centroidOf(pressed)
                                        val span = averageSpan(pressed, centroid)
                                        if (shouldApplyPanZoom(lastCount, pressed.size)) {
                                            val zoom = relativeZoom(lastSpan, span)
                                            val pan = centroid - lastCentroid
                                            val t = applyPanZoom(
                                                viewOffset, viewScale, centroid, pan, zoom
                                            )
                                            val clamped = clampView(t)
                                            viewOffset = clamped.offset
                                            viewScale = clamped.scale
                                        }
                                        lastCentroid = centroid
                                        lastSpan = span
                                        lastCount = pressed.size
                                    } else if (!cancelled) {
                                        val change = pressed.first()
                                        if (!hasMoved) {
                                            if ((change.position - down.position)
                                                    .getDistance() > touchSlop
                                            ) {
                                                hasMoved = true
                                                currentPoints.add(down.position)
                                                currentPoints.add(change.position)
                                            }
                                        } else {
                                            currentPoints.add(change.position)
                                        }
                                        lastCount = 1
                                    }
                                    pressed.forEach { it.consume() }
                                }
                                if (!cancelled && hasMoved && currentPoints.isNotEmpty()) {
                                    val documentPoints = currentPoints.map {
                                        val p = toSource(it)
                                        DrawPoint(p.x, p.y)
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
                                            }
                                        ),
                                        canvasSize.width,
                                        canvasSize.height
                                    )
                                }
                                currentPoints.clear()
                            }
                        }
                    }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerBackground = renderedContent?.outerBackground?.let { Color(it) }
                    ?: backgroundColor
                drawRect(outerBackground)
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

                            // Manilla de rotación (arriba del objeto).
                            val rotateHandle = Offset(
                                pending.rect.center.x,
                                pending.rect.top - 28.dp.toPx()
                            )
                            drawLine(
                                color = selectionColor,
                                start = Offset(pending.rect.center.x, pending.rect.top),
                                end = rotateHandle,
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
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
                        val activeBrush =
                            if (isEraser || isShape) BrushType.Pen else brushType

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
                peerViewportScreen?.let { rect ->
                    drawRect(
                        color = peerViewportColor.copy(
                            alpha = if (peerViewportFresh) 0.9f else 0.45f
                        ),
                        topLeft = rect.topLeft,
                        size = rect.size,
                        style = StrokeStyle(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(10f, 8f),
                                0f
                            )
                        )
                    )
                }
            }
            peerViewportScreen?.let { rect ->
                Text(
                    text = vm.peerLabel,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (rect.left + 4.dp.toPx()).roundToInt(),
                                (rect.top + 4.dp.toPx()).roundToInt()
                            )
                        }
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            peerViewportColor.copy(
                                alpha = if (peerViewportFresh) 1f else 0.6f
                            )
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
            if (isPlacingPhoto) {
                Text(
                    text = "Sobre la foto: moverla · 2 dedos: escalar · fondo: mover vista",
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
                    text = "Sobre el objeto: mover · esquinas: tamaño · ↻: girar · fondo: mover vista",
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
            pendingShape?.let { pending ->
                val handle = rotateHandleCenter(pending, 28f * density)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateRight,
                    contentDescription = "Girar",
                    tint = selectionColor,
                    modifier = Modifier
                        .offset {
                            val half = 28.dp.toPx() / 2f
                            IntOffset(
                                (handle.x - half).roundToInt(),
                                (handle.y - half).roundToInt()
                            )
                        }
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, selectionColor, CircleShape)
                        .padding(4.dp)
                )
            }
            if (!historyReady) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(pageShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (!vm.persistenceAvailable) {
                                "Sin conexión · reintentando…"
                            } else {
                                "Cargando el dibujo de la pareja…"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!vm.persistenceAvailable) {
                            TextButton(onClick = { allowOfflineDrawing = true }) {
                                Text("Dibujar sin conexión")
                            }
                        }
                    }
                }
            }
        }
        }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
        if (!isPlacingPhoto && pendingShape == null) {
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
        }

        if (isPlacingPhoto) {
            PlacementBar(
                onCancel = { if (!isSavingPhoto) cancelPhotoPlacement() },
                cancelEnabled = !isSavingPhoto,
                onConfirm = confirmPhotoPlacement,
                confirmEnabled = !isSavingPhoto
            )
        }

        if (pendingShape != null) {
            PlacementBar(
                onCancel = { pendingShape = null },
                onConfirm = commitPendingShape
            )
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
            onTimeLapse = {
                showMore = false
                runWithStoragePermission { vm.exportTimeLapse(vm.drawing, timeLapseResult) }
            },
            onBackgroundColor = { vm.setBackgroundColor(it) }
        )
    }

    vm.timeLapseProgress?.let { progress ->
        TimeLapseProgressDialog(progress)
    }
}

/** Barra compacta de confirmación para colocar una foto o un objeto. */
@Composable
private fun PlacementBar(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    cancelEnabled: Boolean = true,
    confirmEnabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = true, onClick = {})
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            enabled = cancelEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Text("Cancelar")
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Text("Colocar")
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

/** Centro de la manilla de rotación, [distance] px por encima del objeto. */
private fun rotateHandleCenter(shape: PendingShape, distance: Float): Offset {
    val center = shape.rect.center
    val halfH = shape.rect.height / 2f
    return center + rotateVector(Offset(0f, -(halfH + distance)), shape.rotation)
}

/** true si [position] cae dentro del objeto (teniendo en cuenta su rotación). */
private fun containsPoint(shape: PendingShape, position: Offset): Boolean {
    val center = shape.rect.center
    val local = rotateVector(position - center, -shape.rotation)
    val halfW = shape.rect.width / 2f
    val halfH = shape.rect.height / 2f
    return abs(local.x) <= halfW && abs(local.y) <= halfH
}

/** true si [position] cae dentro de la foto que se está colocando. */
private fun photoContains(
    canvasSize: IntSize,
    image: ImageBitmap,
    photoOffset: Offset,
    photoScale: Float,
    position: Offset
): Boolean {
    if (canvasSize.width <= 0 || canvasSize.height <= 0) return false
    val fit = min(
        canvasSize.width / image.width.toFloat(),
        canvasSize.height / image.height.toFloat()
    )
    val drawScale = fit * photoScale
    val drawWidth = image.width * drawScale
    val drawHeight = image.height * drawScale
    val left = (canvasSize.width - drawWidth) / 2f + photoOffset.x
    val top = (canvasSize.height - drawHeight) / 2f + photoOffset.y
    return position.x in left..(left + drawWidth) && position.y in top..(top + drawHeight)
}

/** Herramientas que actúan con un toque (no dibujan un trazo). */
private fun isTapTool(tool: DrawTool): Boolean = when (tool) {
    DrawTool.Fill, DrawTool.Eyedropper, DrawTool.Shape, DrawTool.Emoji -> true
    else -> false
}

/** Centro (promedio) de los dedos presionados. */
private fun centroidOf(changes: List<PointerInputChange>): Offset {
    var sum = Offset.Zero
    for (change in changes) sum += change.position
    return sum / changes.size.toFloat()
}

/** Distancia media de los dedos a su centro, usada para el zoom. */
private fun averageSpan(changes: List<PointerInputChange>, centroid: Offset): Float {
    if (changes.isEmpty()) return 0f
    var sum = 0f
    for (change in changes) sum += (change.position - centroid).getDistance()
    return sum / changes.size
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
