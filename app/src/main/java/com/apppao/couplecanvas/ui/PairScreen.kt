package com.apppao.couplecanvas.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.apppao.couplecanvas.AppProfile
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.sync.SyncStatus

@Composable
fun PairScreen(vm: PaoViewModel, onBack: () -> Unit) {
    var code by remember { mutableStateOf(vm.roomCode.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingProfile by remember { mutableStateOf<AppProfile?>(null) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            message = "Activa las notificaciones para ver el aviso de conexión"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text("Pareja", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            SyncBadge(vm.syncStatus)
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = "Código de pareja",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Escriban el mismo código en los dos teléfonos y el lienzo se compartirá en tiempo real.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = code,
            onValueChange = { code = it.uppercase().take(8) },
            label = { Text("Código (8 caracteres)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Monospace,
                letterSpacing = 6.sp
            ),
            trailingIcon = {
                if (code.isNotBlank()) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(code))
                        message = "Código copiado: $code"
                    }) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copiar código"
                        )
                    }
                }
            }
        )

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    vm.connectRoom(code)
                    message = if (code.isBlank()) {
                        "Modo local activado"
                    } else {
                        "Sala guardada: ${vm.roomCode ?: "-"}"
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Conectar")
            }
            OutlinedButton(
                onClick = {
                    code = vm.newRoomCode()
                    message = "Código generado: $code"
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Generar")
            }
        }

        message?.let {
            Spacer(Modifier.height(16.dp))
            Text(text = it, color = MaterialTheme.colorScheme.primary)
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = "¿Quién usa este teléfono?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Elige quién usa este teléfono. Cada uno solo puede editar sus propios mensajes.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            AppProfile.entries.forEach { option ->
                if (vm.profile == option) {
                    Button(
                        onClick = { pendingProfile = option },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(vm.nameFor(option))
                    }
                } else {
                    OutlinedButton(
                        onClick = { pendingProfile = option },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(vm.nameFor(option))
                    }
                }
                if (option != AppProfile.entries.last()) {
                    Spacer(Modifier.width(10.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "En este teléfono: ${vm.profile?.let { vm.nameFor(it) } ?: "sin elegir"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Nombres",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Así apareceréis en la app (por ejemplo, en el encuadre compartido).",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        val isPao = vm.profile == AppProfile.Pao
        OutlinedTextField(
            value = if (isPao) vm.namePao else vm.nameYo,
            onValueChange = { if (isPao) vm.updateNamePao(it) else vm.updateNameYo(it) },
            label = { Text("Tu nombre") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = if (isPao) vm.nameYo else vm.namePao,
            onValueChange = { if (isPao) vm.updateNameYo(it) else vm.updateNamePao(it) },
            label = { Text("Nombre de tu pareja") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (!vm.persistenceAvailable) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "El historial en la nube no está configurado. Ejecuta el SQL de supabase/schema.sql para que los dibujos se guarden y se recuperen al entrar.",
                color = Color(0xFFB3261E),
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Segundo plano",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Mantener conexión al salir",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Evita que se desconecte al pasar la app a segundo plano. Muestra una notificación fija.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = vm.keepAlive,
                onCheckedChange = { enabled ->
                    vm.setKeepAliveEnabled(enabled)
                    if (enabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    }
                }
            )
        }
        if (vm.roomCode == null) {
            Text(
                text = "Conecta una sala para que la conexión se mantenga.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (vm.keepAlive) {
            TextButton(onClick = { openBatterySettings(context) }) {
                Text("Permitir en segundo plano (batería)")
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = "Cómo probar el fondo de pantalla",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "• Botón «Fondo»: fija el último dibujo como fondo al instante.\n" +
                "• Widget: mantén pulsado el inicio → Widgets → SunnyDay.\n" +
                "• Fondo animado: Ajustes → Fondo de pantalla → Fondos animados → SunnyDay.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    pendingProfile?.let { option ->
        AlertDialog(
            onDismissRequest = { pendingProfile = null },
            title = { Text("¿Este teléfono es de ${vm.nameFor(option)}?") },
            text = {
                Text(
                    "Los mensajes que escribas se guardarán como de ${vm.nameFor(option)}. " +
                        "Solo ${vm.nameFor(option)} podrá editarlos o borrarlos."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.selectProfile(option)
                        pendingProfile = null
                    }
                ) {
                    Text("Sí, soy ${vm.nameFor(option)}")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingProfile = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun openBatterySettings(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        .setData(packageUri)
    runCatching { context.startActivity(request) }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
private fun SyncBadge(status: SyncStatus) {
    val color = when (status) {
        SyncStatus.Connected -> Color(0xFF2E9E5B)
        SyncStatus.Connecting -> Color(0xFFE0A020)
        SyncStatus.Disconnected -> Color(0xFF8A8A8A)
    }
    val label = when (status) {
        SyncStatus.Connected -> "En vivo"
        SyncStatus.Connecting -> "Conectando"
        SyncStatus.Disconnected -> "Sin conexión"
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}
