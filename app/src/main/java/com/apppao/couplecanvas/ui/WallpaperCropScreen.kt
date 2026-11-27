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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    val frameRatio = (metrics.widthPixels.toFloat() / metrics.heightPixels.coerceAtLeast(1))
        .coerceIn(0.35f, 1.2f)

    val initial = vm.wallpaperCrop
    var zoom by remember { mutableFloatStateOf(initial?.zoom ?: 1f) }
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
                crop = WallpaperCrop(zoom = zoom, centerX = centerX, centerY = centerY)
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
                text = "  Recortar fondo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "Elige la zona del dibujo que quieres ver como fondo. Arrastra para moverla y pellizca para acercar.",
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val frameWidth = min(maxWidth.value, maxHeight.value * frameRatio).dp
            val frameHeight = (frameWidth.value / frameRatio).dp

            Box(
                modifier = Modifier
                    .size(frameWidth, frameHeight)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val image = preview ?: return@detectTransformGestures
                            if (size.width <= 0 || size.height <= 0) {
                                return@detectTransformGestures
                            }
                            val newZoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                            val (baseWidth, baseHeight) = WallpaperCrop.baseFractions(
                                image.width,
                                image.height,
                                size.width,
                                size.height
                            )
                            val widthFraction = baseWidth / newZoom
                            val heightFraction = baseHeight / newZoom
                            val deltaX = pan.x / size.width * widthFraction
                            val deltaY = pan.y / size.height * heightFraction

                            centerX = (centerX - deltaX)
                                .coerceIn(widthFraction / 2f, 1f - widthFraction / 2f)
                            centerY = (centerY - deltaY)
                                .coerceIn(heightFraction / 2f, 1f - heightFraction / 2f)
                            zoom = newZoom
                        }
                    }
            ) {
                val image = preview
                if (image == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Preparando vista previa…")
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val crop = WallpaperCrop(
                            zoom = zoom,
                            centerX = centerX,
                            centerY = centerY
                        )
                        val source = WallpaperCrop.sourceRect(
                            image.width,
                            image.height,
                            size.width.roundToInt(),
                            size.height.roundToInt(),
                            crop
                        )
                        drawImage(
                            image = image,
                            srcOffset = IntOffset(
                                source.left.roundToInt(),
                                source.top.roundToInt()
                            ),
                            srcSize = IntSize(
                                source.width().roundToInt(),
                                source.height().roundToInt()
                            ),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(
                                size.width.roundToInt(),
                                size.height.roundToInt()
                            ),
                            filterQuality = FilterQuality.High
                        )
                    }
                }
            }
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
                        WallpaperCrop(zoom = zoom, centerX = centerX, centerY = centerY)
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
