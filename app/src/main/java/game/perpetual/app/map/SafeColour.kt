package game.perpetual.app.map

import kotlin.math.roundToInt

/**
 * The colour-blind safe palette of spec 9.5 for one 0xAARRGGBB ground colour: `clamp(c − 0.5 × (c.red − c.green), 0, 1)` on all three
 * channels. What differs only between red and green then differs in brightness. The map does the same in its ground shader.
 */
fun safeColour(argb: Int): Int {
    val red = argb shr 16 and 0xFF
    val green = argb shr 8 and 0xFF
    val blue = argb and 0xFF
    val shift = 0.5f * (red - green)

    fun moved(c: Int) = (c - shift).roundToInt().coerceIn(0, 255)
    return (argb and 0xFF000000.toInt()) or (moved(red) shl 16) or (moved(green) shl 8) or moved(blue)
}
