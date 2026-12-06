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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.apppao.couplecanvas.data.fitAllRects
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
    var scale by remember { mutableFloatStateOf(initial?.scale ?: 1f) }
    var offsetX by remember { mutableFloatStateOf(initial?.offsetX ?: 0f) }
    var offsetY by remember { mutableFloatStateOf(initial?.offsetY ?: 0f) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var applying by remember { mutableStateOf(false) }

    // Contenido completo del dibujo, igual que la vista del inicio.
    LaunchedEffect(vm.drawing) {
        val rendered = withContext(Dispatchers.Default) {
            vm.renderContent(vm.drawing)
        }
        preview = rendered.bitmap.asImageBitmap()
    }

    val resetView: () -> Unit = {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }
    val setScale: (Float) -> Unit = { requested ->
        scale = requested.coerceIn(WallpaperCrop.MIN_SCALE, WallpaperCrop.MAX_SCALE)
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
            vm.setAsWallpaper(
                target = target,
                crop = WallpaperCrop(scale = scale, offsetX = offsetX, offsetY = offsetY),
                onDone = onApplied
            )
        }
    }

    val borderColor = MaterialTheme.colorScheme.primary
    val backgroundColor = remember(preview) {
        preview?.asAndroidBitmap()?.let { Color(it.getPixel(0, 0)) } ?: Color.White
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
                text = "Ajustar fondo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "Pellizca para acercar o alejar y arrastra para mover. Lo que queda dentro del marco es el fondo.",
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
                                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                    if (size.width <= 0 || size.height <= 0) return@detectTransformGestures
                                    val frameHeight = min(
                                        size.height.toFloat(),
                                        size.width / screenAspect
                                    )
                                    val frameWidth = frameHeight * screenAspect
                                    val frameLeft = (size.width - frameWidth) / 2f
                                    val frameTop = (size.height - frameHeight) / 2f
                                    val frameCenter = Offset(
                                        frameLeft + frameWidth / 2f,
                                        frameTop + frameHeight / 2f
                                    )
                                    val oldOffset = Offset(
                                        offsetX * frameWidth,
                                        offsetY * frameHeight
                                    )
                                    val transformed = applyPanZoom(
                                        viewOffset = oldOffset,
                                        viewScale = scale,
                                        centroid = centroid - frameCenter,
                                        pan = pan,
                                        zoom = gestureZoom,
                                        minScale = WallpaperCrop.MIN_SCALE,
                                        maxScale = WallpaperCrop.MAX_SCALE
                                    )
                                    scale = transformed.scale
                                    offsetX = transformed.offset.x / frameWidth
                                    offsetY = transformed.offset.y / frameHeight
                                }
                            }
                    ) {
                        val frameHeight = min(size.height, size.width / screenAspect)
                        val frameWidth = frameHeight * screenAspect
                        val frameLeft = (size.width - frameWidth) / 2f
                        val frameTop = (size.height - frameHeight) / 2f
                        val frameRect = Rect(
                            frameLeft,
                            frameTop,
                            frameLeft + frameWidth,
                            frameTop + frameHeight
                        )

                        // Oscurece todo lo que queda fuera del marco.
                        drawRect(Color.Black.copy(alpha = 0.35f))

                        clipRect(
                            left = frameRect.left,
                            top = frameRect.top,
                            right = frameRect.right,
                            bottom = frameRect.bottom
                        ) {
                            drawRect(
                                color = backgroundColor,
                                topLeft = frameRect.topLeft,
                                size = frameRect.size
                            )
                            val (_, contain) = fitAllRects(
                                image.width,
                                image.height,
                                frameWidth.roundToInt().coerceAtLeast(1),
                                frameHeight.roundToInt().coerceAtLeast(1)
                            )
                            val drawWidth = contain.width * scale
                            val drawHeight = contain.height * scale
                            val centerX = frameRect.center.x + offsetX * frameWidth
                            val centerY = frameRect.center.y + offsetY * frameHeight
                            val left = centerX - drawWidth / 2f
                            val top = centerY - drawHeight / 2f
                            drawImage(
                                image = image,
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(
                                    drawWidth.roundToInt().coerceAtLeast(1),
                                    drawHeight.roundToInt().coerceAtLeast(1)
                                ),
                                filterQuality = FilterQuality.High
                            )
                        }

                        drawRect(
                            color = borderColor,
                            topLeft = frameRect.topLeft,
                            size = frameRect.size,
                            style = StrokeStyle(width = 3.dp.toPx())
                        )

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
                text = "Zoom",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(52.dp)
            )
            IconButton(
                onClick = { setScale(scale / 1.25f) },
                enabled = scale > WallpaperCrop.MIN_SCALE,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Alejar")
            }
            Slider(
                value = scale,
                onValueChange = setScale,
                valueRange = WallpaperCrop.MIN_SCALE..WallpaperCrop.MAX_SCALE,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { setScale(scale * 1.25f) },
                enabled = scale < WallpaperCrop.MAX_SCALE,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Acercar")
            }
            Text(
                text = "${(scale * 100).roundToInt()} %",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.width(48.dp)
            )
        }

        OutlinedButton(
            onClick = resetView,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Ver todo el dibujo")
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(4.dp))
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
                        WallpaperCrop(scale = scale, offsetX = offsetX, offsetY = offsetY)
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
                Text("Usar este fondo en el animado")
            }
            Text(
                text = "El ajuste se guarda para el fondo animado; elige SunnyDay en la lista.",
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
                    Text("Restablecer y aplicar el dibujo completo")
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
