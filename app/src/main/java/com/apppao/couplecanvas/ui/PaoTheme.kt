package com.apppao.couplecanvas.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PaoColorScheme = lightColorScheme(
    primary = Color(0xFFE85D8B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E4),
    onPrimaryContainer = Color(0xFF3D0C1E),
    secondary = Color(0xFF8B7BD8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E1FF),
    onSecondaryContainer = Color(0xFF21165A),
    background = Color(0xFFFFF7FA),
    onBackground = Color(0xFF2A1A20),
    surface = Color.White,
    onSurface = Color(0xFF2A1A20),
    surfaceVariant = Color(0xFFF6E7EC),
    onSurfaceVariant = Color(0xFF5D454D)
)

@Composable
fun PaoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PaoColorScheme,
        typography = Typography(),
        content = content
    )
}
