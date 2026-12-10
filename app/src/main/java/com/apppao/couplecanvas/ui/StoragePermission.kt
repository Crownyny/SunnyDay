package com.apppao.couplecanvas.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Devuelve una función que ejecuta [action], pidiendo antes el permiso de
 * almacenamiento si hace falta. En API 26–28 la escritura en la galería pública
 * requiere WRITE_EXTERNAL_STORAGE (permiso runtime); en API 29+ se usa MediaStore
 * y no se necesita. La acción queda guardada y se reanuda al concederse.
 *
 * Limitación aceptada: la acción pendiente vive en `remember` (no en
 * `rememberSaveable`), así que si el dispositivo rota con el diálogo de permiso
 * abierto se pierde y hay que repetir la acción. No hay corrupción ni crash.
 */
@Composable
fun rememberStoragePermissionRunner(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingAction
        pendingAction = null
        if (granted) {
            action?.invoke()
        } else {
            Toast.makeText(
                context,
                "Permiso de almacenamiento necesario",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    return { action ->
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingAction = action
            launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }
}
