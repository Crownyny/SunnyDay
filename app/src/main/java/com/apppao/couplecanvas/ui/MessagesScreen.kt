package com.apppao.couplecanvas.ui

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.apppao.couplecanvas.PaoViewModel
import com.apppao.couplecanvas.TitleStyle
import com.apppao.couplecanvas.model.TitleMessage

@Composable
fun MessagesScreen(vm: PaoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var newText by remember { mutableStateOf("") }
    var quoteText by remember(vm.myQuote?.text) { mutableStateOf(vm.myQuote?.text ?: "") }
    var subtitleText by remember(vm.mySubtitle) { mutableStateOf(vm.mySubtitle) }
    var editing by remember { mutableStateOf<TitleMessage?>(null) }
    var deleting by remember { mutableStateOf<TitleMessage?>(null) }
    val myMessages = remember(vm.titleMessages, vm.authorId, vm.profile) {
        if (vm.profile == null) {
            emptyList()
        } else {
            vm.titleMessages.filter { it.author == vm.authorId && !vm.isQuote(it) }
        }
    }

    LaunchedEffect(Unit) {
        // Al abrir la pantalla se espera ver el estado actual, no el cacheado.
        vm.loadMessages(force = true)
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
            Text(
                text = "Mensajes",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "Aquí eliges lo que aparece en el inicio de la otra persona: frases que rotan o una cita única.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (vm.titleStyle == TitleStyle.Rotating) {
                    Button(
                        onClick = { vm.updateTitleStyle(TitleStyle.Rotating) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Frases") }
                } else {
                    OutlinedButton(
                        onClick = { vm.updateTitleStyle(TitleStyle.Rotating) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Frases") }
                }
                if (vm.titleStyle == TitleStyle.Editorial) {
                    Button(
                        onClick = { vm.updateTitleStyle(TitleStyle.Editorial) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cita editorial") }
                } else {
                    OutlinedButton(
                        onClick = { vm.updateTitleStyle(TitleStyle.Editorial) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cita editorial") }
                }
            }

            if (vm.roomCode == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Conecta una sala para compartir mensajes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(12.dp))

            if (vm.titleStyle == TitleStyle.Editorial) {
                Text(
                    text = "Escribe tu cita para ${vm.partnerName}. Aparecerá en su inicio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = quoteText,
                    onValueChange = { quoteText = it.take(120) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Escribe tu cita") },
                    maxLines = 3,
                    enabled = vm.roomCode != null
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = subtitleText,
                    onValueChange = {
                        subtitleText = it.take(60)
                        vm.updateMySubtitle(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Subtítulo") },
                    singleLine = true,
                    enabled = vm.roomCode != null
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        vm.saveMyQuote(quoteText) { ok ->
                            Toast.makeText(
                                context,
                                if (ok) "Cita guardada" else "No se pudo guardar la cita",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    enabled = quoteText.isNotBlank() && vm.roomCode != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Guardar cita")
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Así lo verá ${vm.partnerName}:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    EditorialTitle(
                        message = quoteText.ifBlank { "Tú y yo, siempre." },
                        subtitle = subtitleText.ifBlank { "Un lienzo para los dos" }
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { newText = it.take(80) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Escribe un mensaje") },
                        singleLine = true,
                        enabled = vm.profile != null && vm.roomCode != null
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            vm.addTitleMessage(newText) { ok ->
                                if (ok) {
                                    newText = ""
                                    Toast.makeText(
                                        context,
                                        "Mensaje añadido",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "No se pudo añadir el mensaje",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = newText.isNotBlank() &&
                            vm.profile != null &&
                            vm.roomCode != null
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Añadir mensaje")
                    }
                }
            }

            if (!vm.messagesAvailable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Falta configurar los mensajes en Supabase. Ejecuta el SQL actualizado (supabase/schema.sql).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (vm.titleStyle == TitleStyle.Rotating) {
        Spacer(Modifier.height(12.dp))

        if (myMessages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Todavía no has escrito mensajes.\nEscribe el primero.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(myMessages, key = { it.id }) { message ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Tú",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { editing = message }) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar")
                            }
                            IconButton(onClick = { deleting = message }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar")
                            }
                        }
                    }
                }
            }
        }
        }
    }

    editing?.let { message ->
        var text by remember(message.id) { mutableStateOf(message.text) }

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Editar mensaje") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(80) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.updateTitleMessage(message, text) { ok ->
                            if (ok) {
                                editing = null
                                Toast.makeText(
                                    context,
                                    "Mensaje actualizado",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "No se pudo actualizar",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = text.isNotBlank()
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    deleting?.let { message ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("¿Eliminar mensaje?") },
            text = { Text(message.text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteTitleMessage(message) { ok ->
                            if (ok) {
                                deleting = null
                                Toast.makeText(
                                    context,
                                    "Mensaje eliminado",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "No se pudo eliminar",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
