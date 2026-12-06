package com.apppao.couplecanvas.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.TitleStyle
import com.apppao.couplecanvas.WallpaperTarget
import com.apppao.couplecanvas.sync.SyncStatus
import com.apppao.couplecanvas.wallpaper.PaoWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random


private fun nextTitleIndex(current: Int, size: Int): Int {
    if (size <= 1) return 0
    var next = Random.nextInt(size)
    while (next == current) {
        next = Random.nextInt(size)
    }
    return next
}

/** Cita editorial: serif con degradado suave y línea con corazón. */
@Composable
internal fun EditorialTitle(
    message: String,
    subtitle: String = "Un lienzo para los dos"
) {
    val gradient = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary,
            Color(0xFF7A5CC0)
        )
    )
    val gold = Color(0xFFC9A27E)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = message.ifBlank { "Tú y yo, siempre." },
                style = TextStyle(
                    brush = gradient,
                    fontFamily = FontFamily.Serif,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 34.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp)
            )
            Text(
                text = "“",
                fontFamily = FontFamily.Serif,
                fontSize = 32.sp,
                lineHeight = 30.sp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(0.6f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(gold)
            )
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = gold,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(14.dp)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(gold)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            fontFamily = FontFamily.Serif,
            fontSize = 13.sp,
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun HomeScreen(
    vm: PaoViewModel,
    onDraw: () -> Unit,
    onPair: () -> Unit,
    onHistory: () -> Unit,
    onMessages: () -> Unit,
    onCropWallpaper: () -> Unit
) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewScale by remember { mutableFloatStateOf(1f) }
    var previewOffset by remember { mutableStateOf(Offset.Zero) }
    var showWallpaperDialog by remember { mutableStateOf(false) }

    val phrases = remember(vm.titleMessages, vm.authorId) {
        vm.titleMessages
            .filter { it.author != vm.authorId && !vm.isQuote(it) }
            .map { it.text }
            .distinct()
    }
    var titleIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(phrases.size) {
        if (titleIndex > phrases.lastIndex) titleIndex = 0
        while (true) {
            delay(25_000)
            titleIndex = nextTitleIndex(titleIndex, phrases.size)
        }
    }

    LaunchedEffect(vm.drawing) {
        val drawing = vm.drawing
        val rendered = withContext(Dispatchers.Default) {
            vm.renderContent(drawing, maxDimension = 2048)
        }
        preview = rendered.bitmap.asImageBitmap()
    }

    val applyWallpaper: (WallpaperTarget) -> Unit = { target ->
        showWallpaperDialog = false
        vm.setAsWallpaper(target) { ok ->
            Toast.makeText(
                context,
                if (ok) "Fondo actualizado" else "No se pudo poner el fondo",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val openLiveWallpaper: () -> Unit = {
        showWallpaperDialog = false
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
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (vm.partnerTitleStyle == TitleStyle.Editorial) {
            EditorialTitle(
                message = vm.partnerQuote ?: "Tú y yo, siempre.",
                subtitle = vm.partnerSubtitle.ifBlank { "Un lienzo para los dos" }
            )
        } else {
            val currentTitle = phrases.getOrNull(titleIndex) ?: "Te amuu <3"
            val titleFontSize = when {
                currentTitle.length <= 22 -> 34.sp
                currentTitle.length <= 32 -> 30.sp
                currentTitle.length <= 42 -> 26.sp
                else -> 22.sp
            }

            Text(
                text = currentTitle,
                fontSize = titleFontSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        titleIndex = nextTitleIndex(titleIndex, phrases.size)
                    }
            )
        }
        if (vm.partnerTitleStyle == TitleStyle.Rotating) {
            Text(
                text = "Un lienzo para los dos",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "toca el título para otra frase",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }

        Spacer(Modifier.height(6.dp))

        val room = vm.roomCode
        if (room != null) {
            val statusText = when (vm.syncStatus) {
                SyncStatus.Connected -> "En vivo"
                SyncStatus.Connecting -> "Conectando…"
                SyncStatus.Disconnected -> "Sin conexión"
            }
            Text(
                text = "Sala $room · $statusText",
                style = MaterialTheme.typography.labelMedium,
                color = if (vm.syncStatus == SyncStatus.Connected) {
                    Color(0xFF2E9E5B)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        } else {
            Text(
                text = "Modo local · conecta con tu pareja",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(20.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val oldScale = previewScale
                            val newScale = (oldScale * zoom).coerceIn(0.25f, 4f)
                            val factor = newScale / oldScale
                            var newOffset =
                                centroid - (centroid - previewOffset) * factor + pan
                            if (newScale <= 1f && oldScale > 1.01f) {
                                newOffset = Offset.Zero
                            }
                            previewOffset = newOffset
                            previewScale = newScale
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bitmap = preview
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Último dibujo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .graphicsLayer {
                                scaleX = previewScale
                                scaleY = previewScale
                                translationX = previewOffset.x
                                translationY = previewOffset.y
                            },
                        contentScale = ContentScale.Fit
                    )

                    if (previewScale < 0.99f ||
                        previewScale > 1.01f ||
                        previewOffset != Offset.Zero
                    ) {
                        Text(
                            text = "Arrastra · Pellizca para acercar/alejar · Toca aquí para centrar",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    previewScale = 1f
                                    previewOffset = Offset.Zero
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = "Todavía no hay dibujos.\n¡Empieza a dibujar!",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onDraw,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Brush, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Dibujar")
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPair,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Conectar")
            }

            OutlinedButton(
                onClick = { showWallpaperDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Fondo")
            }
        }

        Spacer(Modifier.height(2.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = onHistory,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.History, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Historial")
            }
            TextButton(
                onClick = onMessages,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Chat, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Mensajes")
            }
        }
    }

    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text("Fondo de pantalla") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    WallpaperOption(
                        icon = Icons.Default.Crop,
                        title = "Mover y recortar",
                        subtitle = if (vm.wallpaperCrop != null) {
                            "Ajusta el fondo guardado"
                        } else {
                            "Dibujo completo o recorte a tu gusto"
                        },
                        onClick = {
                            showWallpaperDialog = false
                            onCropWallpaper()
                        }
                    )
                    WallpaperOption(
                        icon = Icons.Default.Home,
                        title = "Pantalla de inicio",
                        subtitle = if (vm.wallpaperCrop != null) {
                            "Aplica el recorte guardado"
                        } else {
                            "Solo el home screen"
                        },
                        onClick = { applyWallpaper(WallpaperTarget.Home) }
                    )
                    WallpaperOption(
                        icon = Icons.Default.Lock,
                        title = "Pantalla de bloqueo",
                        subtitle = if (vm.wallpaperCrop != null) {
                            "Aplica el recorte guardado"
                        } else {
                            "Solo la pantalla de bloqueo"
                        },
                        onClick = { applyWallpaper(WallpaperTarget.Lock) }
                    )
                    WallpaperOption(
                        icon = Icons.Default.Wallpaper,
                        title = "Ambas",
                        subtitle = if (vm.wallpaperCrop != null) {
                            "Inicio y bloqueo con el recorte"
                        } else {
                            "Inicio y bloqueo"
                        },
                        onClick = { applyWallpaper(WallpaperTarget.Both) }
                    )
                    WallpaperOption(
                        icon = Icons.Default.Wallpaper,
                        title = "Fondo animado (tiempo real)",
                        subtitle = "Cada trazo se refleja al instante",
                        onClick = openLiveWallpaper
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Mantener actualizado",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Se actualiza solo ~1 s después de cada cambio, mientras SunnyDay esté abierta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = vm.autoWallpaper,
                            onCheckedChange = { vm.setAutoWallpaperEnabled(it) }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showWallpaperDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun WallpaperOption(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
