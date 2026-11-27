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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

    val initial = vm.wallpaperCrop
    var cropZoom by remember { mutableFloatStateOf(initial?.zoom ?: 1f) }
    var centerX by remember { mutableFloatStateOf(initial?.centerX ?: 0.5f) }
    var centerY by remember { mutableFloatStateOf(initial?.centerY ?: 0.5f) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var applying by remember { mutableStateOf(false) }

    LaunchedEffect(vm.drawing) {
        val bitmap = withContext(Dispatchers.Default) {
            vm.render(vm.drawing, 720, 960)
        }
        preview = bitmap.asImageBitmap()
    }

    val apply: (WallpaperTarget) -> Unit = { target ->
        if (!applying) {
            applying = true
            vm.setAsWallpaper(
                target = target,
                crop = WallpaperCrop(
                    zoom = cropZoom,
                    centerX = centerX,
                    centerY = centerY
                )
            ) { ok ->
                applying = false
                Toast.makeText(
                    context,
                    if (ok) "Fondo aplicado" else "No se pudo aplicar el fondo",
                    Toast.LENGTH_SHORT
                ).show()
                if (ok) onBack()
            }
        }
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

    val dimColor = Color.Black.copy(alpha = 0.48f)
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
            text = "Arrastra el recuadro sobre el dibujo para elegir qué se verá. Pellizca o usa el deslizador para hacerlo más pequeño.",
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
                                    if (fitWidth <= 0f || fitHeight <= 0f) {
                                        return@detectTransformGestures
                                    }

                                    val newZoom = (cropZoom * gestureZoom)
                                        .coerceIn(1f, 6f)
                                    val (baseWidth, baseHeight) = WallpaperCrop.baseFractions(
                                        image.width,
                                        image.height,
                                        screenWidth,
                                        screenHeight
                                    )
                                    val widthFraction = baseWidth / newZoom
                                    val heightFraction = baseHeight / newZoom

                                    centerX = (centerX + pan.x / fitWidth)
                                        .coerceIn(widthFraction / 2f, 1f - widthFraction / 2f)
                                    centerY = (centerY + pan.y / fitHeight)
                                        .coerceIn(heightFraction / 2f, 1f - heightFraction / 2f)
                                    cropZoom = newZoom
                                }
                            }
                    ) {
                        val aspect = image.width.toFloat() / image.height.coerceAtLeast(1)
                        val fitWidth = min(size.width, size.height * aspect)
                        val fitHeight = fitWidth / aspect
                        val left = (size.width - fitWidth) / 2f
                        val top = (size.height - fitHeight) / 2f

                        drawRect(previewBackground)
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(
                                fitWidth.roundToInt().coerceAtLeast(1),
                                fitHeight.roundToInt().coerceAtLeast(1)
                            ),
                            filterQuality = FilterQuality.High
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
                        val imageScale = fitWidth / image.width
                        val rect = Rect(
                            left + source.left * imageScale,
                            top + source.top * imageScale,
                            left + source.right * imageScale,
                            top + source.bottom * imageScale
                        )

                        // Oscurece lo que queda fuera del recuadro.
                        if (rect.top > top) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(left, top),
                                size = Size(fitWidth, rect.top - top)
                            )
                        }
                        if (rect.bottom < top + fitHeight) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(left, rect.bottom),
                                size = Size(fitWidth, top + fitHeight - rect.bottom)
                            )
                        }
                        if (rect.left > left) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(left, rect.top),
                                size = Size(rect.left - left, rect.height)
                            )
                        }
                        if (rect.right < left + fitWidth) {
                            drawRect(
                                color = dimColor,
                                topLeft = Offset(rect.right, rect.top),
                                size = Size(left + fitWidth - rect.right, rect.height)
                            )
                        }

                        drawRect(
                            color = borderColor,
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            style = StrokeStyle(width = 3.dp.toPx())
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { setZoom(cropZoom / 1.25f) },
                enabled = cropZoom > 1f
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Alejar")
            }
            Slider(
                value = cropZoom,
                onValueChange = setZoom,
                valueRange = 1f..6f,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { setZoom(cropZoom * 1.25f) },
                enabled = cropZoom < 6f
            ) {
                Icon(Icons.Default.Add, contentDescription = "Acercar")
            }
            Text(
                text = "${(cropZoom * 100).roundToInt()} %",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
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

        Spacer(Modifier.height(12.dp))
    }
}
