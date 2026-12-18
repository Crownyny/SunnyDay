package com.apppao.couplecanvas.data

/**
 * Relleno por inundación sobre un búfer ARGB de píxeles, sin dependencias de
 * Android para poder probarlo en JVM.
 *
 * [fill] modifica [pixels] y devuelve `true` si la región rellenada toca el
 * borde del búfer. Ese aviso lo usa el render para saber si el relleno afectó
 * al fondo exterior (que continúa fuera del bitmap) o a una zona encerrada.
 */
internal object PixelFloodFill {

    fun fill(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        color: Int,
        tolerance: Int
    ): Boolean {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return false
        // El punto puede quedar en el píxel inmediatamente posterior al borde
        // por el redondeo del mapa fuente→bitmap; se pega al borde en vez de
        // descartar el relleno.
        val start = startY.coerceIn(0, height - 1) * width + startX.coerceIn(0, width - 1)
        val target = pixels[start]
        if (target == color) return false

        val visited = java.util.BitSet(pixels.size)
        var stack = IntArray(1024)
        var top = 0
        stack[top++] = start
        visited.set(start)
        var touchesBorder = false

        while (top > 0) {
            val index = stack[--top]
            val pixel = pixels[index]
            if (!isClose(pixel, target, tolerance)) continue
            pixels[index] = blend(color, pixel)

            val x = index % width
            val y = index / width
            if (x == 0 || x == width - 1 || y == 0 || y == height - 1) {
                touchesBorder = true
            }

            if (x > 0) {
                val neighbor = index - 1
                if (!visited.get(neighbor) && isClose(pixels[neighbor], target, tolerance)) {
                    visited.set(neighbor)
                    if (top == stack.size) stack = stack.copyOf(stack.size * 2)
                    stack[top++] = neighbor
                }
            }
            if (x < width - 1) {
                val neighbor = index + 1
                if (!visited.get(neighbor) && isClose(pixels[neighbor], target, tolerance)) {
                    visited.set(neighbor)
                    if (top == stack.size) stack = stack.copyOf(stack.size * 2)
                    stack[top++] = neighbor
                }
            }
            if (y > 0) {
                val neighbor = index - width
                if (!visited.get(neighbor) && isClose(pixels[neighbor], target, tolerance)) {
                    visited.set(neighbor)
                    if (top == stack.size) stack = stack.copyOf(stack.size * 2)
                    stack[top++] = neighbor
                }
            }
            if (y < height - 1) {
                val neighbor = index + width
                if (!visited.get(neighbor) && isClose(pixels[neighbor], target, tolerance)) {
                    visited.set(neighbor)
                    if (top == stack.size) stack = stack.copyOf(stack.size * 2)
                    stack[top++] = neighbor
                }
            }
        }
        return touchesBorder
    }

    /**
     * Color del fondo exterior tras un relleno: solo cambia si la región
     * rellenada tocó el borde del bitmap.
     */
    fun outerBackgroundAfter(previous: Int, fillColor: Int, touchesBorder: Boolean): Int =
        if (touchesBorder) blend(fillColor, previous) else previous

    fun isClose(a: Int, b: Int, tolerance: Int): Boolean =
        Math.abs(red(a) - red(b)) <= tolerance &&
            Math.abs(green(a) - green(b)) <= tolerance &&
            Math.abs(blue(a) - blue(b)) <= tolerance &&
            Math.abs(alpha(a) - alpha(b)) <= tolerance

    fun blend(source: Int, destination: Int): Int {
        val srcAlpha = alpha(source)
        if (srcAlpha == 255) return source
        if (srcAlpha == 0) return destination

        val inverse = 255 - srcAlpha
        val r = (red(source) * srcAlpha + red(destination) * inverse) / 255
        val g = (green(source) * srcAlpha + green(destination) * inverse) / 255
        val b = (blue(source) * srcAlpha + blue(destination) * inverse) / 255
        return argb(255, r, g, b)
    }

    private fun alpha(color: Int) = (color ushr 24) and 0xFF
    private fun red(color: Int) = (color ushr 16) and 0xFF
    private fun green(color: Int) = (color ushr 8) and 0xFF
    private fun blue(color: Int) = color and 0xFF
    private fun argb(a: Int, r: Int, g: Int, b: Int) =
        (a shl 24) or (r shl 16) or (g shl 8) or b
}
