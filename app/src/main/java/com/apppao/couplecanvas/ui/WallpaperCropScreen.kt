package com.apppao.couplecanvas.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.WallpaperTarget
import com.apppao.couplecanvas.data.WallpaperCrop
import com.apppao.couplecanvas.wallpaper.PaoWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun WallpaperCropScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val screenWidth = metrics.widthPixels.coerceAtLeast(1)
    val screenHeight = metrics.heightPixels.coerceAtLeast(1)
    val screenAspect = screenWidth.toFloat() / screenHeight

    val initial = vm.wallpaperCrop
    var cropZoom by remember { mutableFloatStateOf(initial?.zoom ?: 1f) }
    var centerX by remember { mutableFloatStateOf(initial?.centerX ?: 0.5f) }
    var centerY by remember { mutableFloatStateOf(initial?.centerY ?: 0.5f) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var applying by remember { mutableStateOf(false) }
    var fullDrawing by remember { mutableStateOf(false) }

    // Se renderiza a alta resolución y con la misma proporción 3:4 que el fondo
    // final, para que al acercar el recorte no se vea borroso ni difiera del
    // dibujo que realmente se guarda.
    val previewHeight = min(screenHeight, 2048).coerceAtLeast(960)
    val previewWidth = (previewHeight * 3f / 4f).roundToInt().coerceAtLeast(1)
    LaunchedEffect(vm.drawing, previewWidth, previewHeight) {
        val bitmap = withContext(Dispatchers.Default) {
            vm.render(vm.drawing, previewWidth, previewHeight)
        }
        preview = bitmap.asImageBitmap()
    }

    val setZoom: (Float) -> Unit = { requested ->
        val newZoom = requested.coerceIn(1f, 6f)
        val image = preview
        if (image != null) {
            val (baseWidth, baseHeight) = WallpaperCrop.baseFractions(
                image.width,
                image.height,
                screenWidth,
                screenHeight
            )
            val widthFraction = baseWidth / newZoom
            val heightFraction = baseHeight / newZoom
            centerX = centerX.coerceIn(widthFraction / 2f, 1f - widthFraction / 2f)
            centerY = centerY.coerceIn(heightFraction / 2f, 1f - heightFraction / 2f)
        }
        cropZoom = newZoom
    }

    val apply: (WallpaperTarget) -> Unit = { target ->
        if (!applying) {
            applying = true
            val onApplied: (Boolean) -> Unit = { ok ->
                applying = false
                Toast.makeText(
                    context,
                    if (ok) "Fondo aplicado" else "No se pudo aplicar el fondo",
                    Toast.LENGTH_SHORT
                ).show()
                if (ok) onBack()
            }
            if (fullDrawing) {
                vm.clearWallpaperCrop()
                vm.setAsWallpaper(target, onApplied)
            } else {
                vm.setAsWallpaper(
                    target = target,
                    crop = WallpaperCrop(
                        zoom = cropZoom,
                        centerX = centerX,
                        centerY = centerY
                    ),
                    onDone = onApplied
                )
            }
        }
    }

    val dimColor = Color.Black.copy(alpha = 0.5f)
    val borderColor = MaterialTheme.colorScheme.primary
    val previewBackground = MaterialTheme.colorScheme.surfaceVariant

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
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Icon(
                Icons.Default.Crop,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Elegir zona del fondo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = if (fullDrawing) {
                "Dibujo completo: se verá todo el tablero con bordes. Pulsa + para volver al recorte."
            } else {
                "El recuadro rosa es la zona que quedará de fondo. Arrastra el dibujo para moverlo y pellizca o usa el deslizador para acercarlo o alejarlo."
            },
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val image = preview
                if (image == null) {
                    Text(
                        text = "Preparando vista previa…",
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .pointerInput(image, screenWidth, screenHeight) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    if (size.width <= 0 || size.height <= 0) {
                                        return@detectTransformGestures
                                    }
                                    val imageAspect = image.width.toFloat() /
                                        image.height.coerceAtLeast(1)
                                    val fitWidth = min(
                                        size.width.toFloat(),
                                        size.height * imageAspect
                                    )
                                    val fitHeight = fitWidth / imageAspect
                                    val frameHeight = min(fitHeight, fitWidth / screenAspect)
                                    val frameWidth = frameHeight * screenAspect
                                    if (frameWidth <= 0f || frameHeight <= 0f) {
                                        return@detectTransformGestures
                                    }

                                    val newZoom = (cropZoom * gestureZoom)
                                        .coerceIn(1f, 6f)
                                    val (baseWidth, baseHeight) =
                                        WallpaperCrop.baseFractions(
                                            image.width,
                                            image.height,
                                            screenWidth,
                                            screenHeight
                                        )
                                    val widthFraction = baseWidth / newZoom
                                    val heightFraction = baseHeight / newZoom

                                    val deltaX = pan.x / frameWidth * widthFraction
                                    val deltaY = pan.y / frameHeight * heightFraction

                                    centerX = (centerX - deltaX)
                                        .coerceIn(
                                            widthFraction / 2f,
                                            1f - widthFraction / 2f
                                        )
                                    centerY = (centerY - deltaY)
                                        .coerceIn(
                                            heightFraction / 2f,
                                            1f - heightFraction / 2f
                                        )
                                    cropZoom = newZoom
                                }
                            }
                    ) {
                        val aspect = image.width.toFloat() / image.height.coerceAtLeast(1)
                        val fitWidth = min(size.width, size.height * aspect)
                        val fitHeight = fitWidth / aspect
                        val frameHeight = min(fitHeight, fitWidth / screenAspect)
                        val frameWidth = frameHeight * screenAspect
                        val frameLeft = (size.width - frameWidth) / 2f
                        val frameTop = (size.height - frameHeight) / 2f
                        val frameRect = androidx.compose.ui.geometry.Rect(
                            frameLeft,
                            frameTop,
                            frameLeft + frameWidth,
                            frameTop + frameHeight
                        )

                        val crop = WallpaperCrop(
                            zoom = cropZoom,
                            centerX = centerX,
                            centerY = centerY
                        )
                        val source = WallpaperCrop.sourceRect(
                            image.width,
                            image.height,
                            screenWidth,
                            screenHeight,
                            crop
                        )
                        val scale = frameWidth / source.width()
                        val drawLeft = frameLeft - source.left * scale
                        val drawTop = frameTop - source.top * scale
                        val drawWidth = image.width * scale
                        val drawHeight = image.height * scale

                        drawRect(previewBackground)

                        drawRect(
                            color = Color.White,
                            topLeft = Offset(drawLeft, drawTop),
                            size = Size(drawWidth, drawHeight)
                        )
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(
                                drawLeft.roundToInt(),
                                drawTop.roundToInt()
                            ),
                            dstSize = IntSize(
                                drawWidth.roundToInt().coerceAtLeast(1),
                                drawHeight.roundToInt().coerceAtLeast(1)
                            ),
                            filterQuality = FilterQuality.High
                        )

                        // Oscurece todo lo que queda fuera del recuadro fijo.
                        if (frameRect.top > 0f) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(0f, 0f),
                                size = Size(size.width, frameRect.top)
                            )
                        }
                        if (frameRect.bottom < size.height) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(0f, frameRect.bottom),
                                size = Size(size.width, size.height - frameRect.bottom)
                            )
                        }
                        if (frameRect.left > 0f) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(0f, frameRect.top),
                                size = Size(frameRect.left, frameRect.height)
                            )
                        }
                        if (frameRect.right < size.width) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(frameRect.right, frameRect.top),
                                size = Size(size.width - frameRect.right, frameRect.height)
                            )
                        }

                        drawRect(
                            color = borderColor,
                            topLeft = Offset(frameRect.left, frameRect.top),
                            size = Size(frameRect.width, frameRect.height),
                            style = StrokeStyle(width = 3.dp.toPx())
                        )

                        // Rejilla de tercios: ayuda a componer el encuadre real.
                        val gridColor = Color.White.copy(alpha = 0.55f)
                        val gridWidth = 1.dp.toPx()
                        val thirdW = frameRect.width / 3f
                        val thirdH = frameRect.height / 3f
                        for (i in 1..2) {
                            val x = frameRect.left + thirdW * i
                            drawLine(
                                color = gridColor,
                                start = Offset(x, frameRect.top),
                                end = Offset(x, frameRect.bottom),
                                strokeWidth = gridWidth
                            )
                            val y = frameRect.top + thirdH * i
                            drawLine(
                                color = gridColor,
                                start = Offset(frameRect.left, y),
                                end = Offset(frameRect.right, y),
                                strokeWidth = gridWidth
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tablero",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(72.dp)
            )
            IconButton(
                onClick = { setZoom(cropZoom / 1.25f) },
                enabled = cropZoom > 1f,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Alejar tablero")
            }
            Slider(
                value = cropZoom,
                onValueChange = setZoom,
                valueRange = 1f..6f,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { setZoom(cropZoom * 1.25f) },
                enabled = cropZoom < 6f,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Acercar tablero")
            }
            Text(
                text = "${(cropZoom * 100).roundToInt()} %",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.width(48.dp)
            )
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "Usar como fondo en:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { apply(WallpaperTarget.Home) },
                    enabled = !applying,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Inicio")
                }
                Button(
                    onClick = { apply(WallpaperTarget.Lock) },
                    enabled = !applying,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Bloqueo")
                }
                Button(
                    onClick = { apply(WallpaperTarget.Both) },
                    enabled = !applying,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Ambos")
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    vm.saveWallpaperCrop(
                        WallpaperCrop(
                            zoom = cropZoom,
                            centerX = centerX,
                            centerY = centerY
                        )
                    )
                    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(context, PaoWallpaperService::class.java)
                        )
                    }
                    runCatching { context.startActivity(intent) }
                        .onFailure {
                            Toast.makeText(
                                context,
                                "Abre Ajustes → Fondo de pantalla → Fondos animados → SunnyDay",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                },
                enabled = !applying,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Usar este recorte en el fondo animado")
            }
            Text(
                text = "El recorte se guarda para el fondo animado; elige SunnyDay en la lista.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )

            if (vm.wallpaperCrop != null) {
                TextButton(
                    onClick = {
                        vm.clearWallpaperCrop()
                        vm.setAsWallpaper(vm.wallpaperTarget) { ok ->
                            Toast.makeText(
                                context,
                                if (ok) {
                                    "Fondo completo aplicado"
                                } else {
                                    "No se pudo aplicar el fondo"
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                            if (ok) onBack()
                        }
                    },
                    enabled = !applying,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Quitar recorte y aplicar el dibujo completo")
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
