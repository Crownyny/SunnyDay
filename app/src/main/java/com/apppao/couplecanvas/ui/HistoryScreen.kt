package com.apppao.couplecanvas.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.data.DrawingRepository
import com.apppao.couplecanvas.data.GallerySaver
import com.apppao.couplecanvas.data.HistoryEntry
import com.apppao.couplecanvas.data.HistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runWithStoragePermission = rememberStoragePermissionRunner()
    var entries by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<HistoryEntry?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        entries = withContext(Dispatchers.IO) {
            val repository = HistoryRepository(context, DrawingRepository(context))
            // Repara una vez los PNG antiguos recortados (se regeneran del JSON).
            repository.repairRendersOnce(version = 2)
            repository.list()
        }
        vm.refreshHistory()
        entries = withContext(Dispatchers.IO) {
            HistoryRepository(context, DrawingRepository(context)).list()
        }
        loading = false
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
            Text("Historial", style = MaterialTheme.typography.titleLarge)
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Sincronizando historial…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "Todavía no hay dibujos guardados.\nCada día se guardará aquí el dibujo anterior.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(entries, key = { it.day }) { entry ->
                    HistoryCard(entry = entry, onClick = { selected = entry })
                }
            }
        }
    }

    selected?.let { entry ->
        HistoryViewer(
            entry = entry,
            onDismiss = { selected = null },
            onTimeLapse = {
                scope.launch {
                    val repository = HistoryRepository(context, DrawingRepository(context))
                    val drawing = withContext(Dispatchers.IO) { repository.drawing(entry.day) }
                    if (drawing == null) {
                        Toast.makeText(
                            context,
                            "Este día no tiene trazos para animar",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        runWithStoragePermission {
                            vm.exportTimeLapse(drawing) { ok ->
                                Toast.makeText(
                                    context,
                                    if (ok) "Time-lapse guardado en Películas/SunnyDay"
                                    else "No se pudo crear el vídeo",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }
        )
    }

    vm.timeLapseProgress?.let { progress ->
        TimeLapseProgressDialog(progress)
    }
}

@Composable
private fun HistoryCard(entry: HistoryEntry, onClick: () -> Unit) {
    var image by remember(entry.day) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(entry.day) {
        image = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(entry.file.absolutePath)?.asImageBitmap()
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = image
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Dibujo del ${formatDay(entry.day)}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            Text(
                text = formatDay(entry.day),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun HistoryViewer(
    entry: HistoryEntry,
    onDismiss: () -> Unit,
    onTimeLapse: () -> Unit
) {
    val context = LocalContext.current
    var image by remember(entry.day) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(entry.day) {
        image = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(entry.file.absolutePath)?.asImageBitmap()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp)
        ) {
            Text(
                text = formatDay(entry.day),
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = image
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Dibujo del ${formatDay(entry.day)}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cerrar")
                }
                Button(
                    onClick = {
                        val bitmap = image
                        if (bitmap != null) {
                            val ok = runCatching {
                                GallerySaver.save(context, bitmap.asAndroidBitmap())
                            }.isSuccess
                            Toast.makeText(
                                context,
                                if (ok) "Guardado en la galería" else "No se pudo guardar",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar")
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = onTimeLapse,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Movie, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Exportar time-lapse")
            }
        }
    }
}

private fun formatDay(day: String): String = runCatching {
    LocalDate.parse(day).format(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    )
}.getOrDefault(day)
