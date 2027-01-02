package game.perpetual.app.map

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The colour-blind safe palette of spec 9.5: `clamp(c − 0.5 × (c.red − c.green), 0, 1)` on all three channels. */
class SafeColourTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun greysStayAsTheyAre() {
        for (v in listOf(0, 90, 255)) assertEquals(argb(v, v, v), safeColour(argb(v, v, v)))
    }

    @Test
    fun redsGetDarkerAndGreensLighter() {
        // red − green = 200/255, so every channel loses 100
        assertEquals(argb(120, 0, 0), safeColour(argb(220, 20, 60)))
        // red − green = −200/255, so every channel gains 100
        assertEquals(argb(120, 255, 160), safeColour(argb(20, 220, 60)))
    }

    @Test
    fun aRedAndAGreenOfOneBrightnessAreToldApartByBrightness() {
        val red = safeColour(argb(160, 100, 60))
        val green = safeColour(argb(100, 160, 60))
        assertTrue((green shr 16 and 0xFF) + (green shr 8 and 0xFF) > (red shr 16 and 0xFF) + (red shr 8 and 0xFF))
    }

    @Test
    fun theShaderUsesTheSameFormulaOnTheGroundOnly() {
        assertTrue("if (uSafe) c = clamp(c - 0.5 * (c.r - c.g), 0.0, 1.0);" in Shaders.GROUND_FRAGMENT)
        assertTrue("uSafe" !in Shaders.CROWD_FRAGMENT)
    }
}
