package com.apppao.couplecanvas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apppao.couplecanvas.PaoViewModel

@Composable
fun PaoApp(vm: PaoViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf("home") }

    val lifecycleOwner = LocalLifecycleOwner.current
    var firstResume by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (firstResume) {
                    firstResume = false
                } else {
                    vm.refreshSync()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = screen != "home") {
        screen = "home"
    }

    when (screen) {
        "canvas" -> CanvasScreen(vm = vm, onBack = { screen = "home" })
        "pair" -> PairScreen(vm = vm, onBack = { screen = "home" })
        "history" -> HistoryScreen(vm = vm, onBack = { screen = "home" })
        "messages" -> MessagesScreen(vm = vm, onBack = { screen = "home" })
        "wallpaper_crop" -> WallpaperCropScreen(vm = vm, onBack = { screen = "home" })
        else -> HomeScreen(
            vm = vm,
            onDraw = { screen = "canvas" },
            onPair = { screen = "pair" },
            onHistory = { screen = "history" },
            onMessages = { screen = "messages" },
            onCropWallpaper = { screen = "wallpaper_crop" }
        )
    }
}
