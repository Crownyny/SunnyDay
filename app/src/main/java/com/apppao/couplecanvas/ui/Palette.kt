package com.apppao.couplecanvas.ui

import androidx.compose.ui.graphics.Color

/** Paleta principal de la app (se mantiene la misma que ya usaba). */
val AppPalette = listOf(
    Color(0xFF111111),
    Color(0xFF5B5B5B),
    Color(0xFFE85D8B),
    Color(0xFFD81B60),
    Color(0xFF8B7BD8),
    Color(0xFF4C9AFF),
    Color(0xFF26C6DA),
    Color(0xFF26A69A),
    Color(0xFF37B26C),
    Color(0xFF9CCC65),
    Color(0xFFFFB020),
    Color(0xFFE53935)
)

/**
 * Fondo del «escritorio» alrededor del lienzo. Debe contrastar con todos los
 * fondos de [BackgroundPalette] para que se vea qué zona no es trazable.
 */
val CanvasDesk = Color(0xFFEADDE3)

/** Borde sutil del lienzo: marca dónde empieza el área trazable. */
val CanvasPageBorder = Color(0x332A1A20)

/** Fondos suaves para el lienzo. */
val BackgroundPalette = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFFFF3D6),
    Color(0xFFFFE4EC),
    Color(0xFFE3F2FD),
    Color(0xFFE8F5E9),
    Color(0xFF263238)
)
