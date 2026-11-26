package com.apppao.couplecanvas.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerSheet(
    initialColor: Color,
    recentColors: List<Long>,
    onDismiss: () -> Unit,
    onPick: (Color) -> Unit
) {
    val hsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }

    val current = Color.hsv(hue % 360f, saturation, value)
    val hex = "#" + (current.toArgb() and 0xFFFFFF)
        .toString(16)
        .uppercase()
        .padStart(6, '0')

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(current)
                        .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                )
            }

            Spacer(Modifier.height(16.dp))

            SvSquare(
                hue = hue,
                saturation = saturation,
                value = value
            ) { newSaturation, newValue ->
                saturation = newSaturation
                value = newValue
            }

            Spacer(Modifier.height(14.dp))

            HueBar(hue = hue) { newHue -> hue = newHue }

            Spacer(Modifier.height(10.dp))

            Text(
                text = hex,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Paleta",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            AppPalette.chunked(6).forEach { rowColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowColors.forEach { preset ->
                        ColorDot(
                            color = preset,
                            selected = preset == current,
                            onClick = { onPick(preset) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (recentColors.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Recientes",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    recentColors.forEach { argb ->
                        val recent = Color(argb.toInt())
                        ColorDot(
                            color = recent,
                            selected = recent == current,
                            onClick = { onPick(recent) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Button(
                onClick = { onPick(current) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Usar color")
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancelar")
            }
        }
    }
}

@Composable
private fun ColorDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color(0x33000000)
                },
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun SvSquare(
    hue: Float,
    saturation: Float,
    value: Float,
    onChanged: (Float, Float) -> Unit
) {
    var squareSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(16.dp))
            .onSizeChanged { squareSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun update(offset: Offset) {
                        if (squareSize.width == 0 || squareSize.height == 0) return
                        val newSaturation =
                            (offset.x / squareSize.width).coerceIn(0f, 1f)
                        val newValue =
                            1f - (offset.y / squareSize.height).coerceIn(0f, 1f)
                        onChanged(newSaturation, newValue)
                    }

                    val down = awaitFirstDown()
                    update(down.position)

                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            update(change.position)
                            change.consume()
                        }
                        pressed = change.pressed
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pureHue = Color.hsv(hue % 360f, 1f, 1f)
            drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

            val center = Offset(
                x = saturation * size.width,
                y = (1f - value) * size.height
            )
            drawCircle(Color.White, radius = 9.dp.toPx(), center = center)
            drawCircle(
                color = Color.Black,
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun HueBar(
    hue: Float,
    onChanged: (Float) -> Unit
) {
    var barWidth by remember { mutableStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(CircleShape)
            .onSizeChanged { barWidth = it.width }
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun update(offset: Offset) {
                        if (barWidth == 0) return
                        onChanged(((offset.x / barWidth) * 360f).coerceIn(0f, 359.9f))
                    }

                    val down = awaitFirstDown()
                    update(down.position)

                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            update(change.position)
                            change.consume()
                        }
                        pressed = change.pressed
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red
                    )
                )
            )

            val center = Offset(
                x = (hue / 360f) * size.width,
                y = size.height / 2f
            )
            drawCircle(Color.White, radius = 10.dp.toPx(), center = center)
            drawCircle(
                color = Color.Black,
                radius = 10.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}
