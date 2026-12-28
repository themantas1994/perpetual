package game.perpetual.core.world

import game.perpetual.core.contracts.Rng

/**
 * Value noise over a square map, from 0 to 1: random values on a lattice of spacing [wavelength], smoothly joined, plus
 * [octaves] - 1 finer layers, each of half the wavelength and half the weight.
 */
internal fun valueNoise(side: Int, wavelength: Float, octaves: Int, rng: Rng): FloatArray {
    val sum = FloatArray(side * side)
    var spacing = wavelength
    var weight = 1f
    repeat(octaves) {
        val points = (side / spacing).toInt() + 2
        val lattice = FloatArray(points * points) { rng.float() }
        for (y in 0 until side) {
            val gy = y / spacing
            val y0 = gy.toInt()
            val fy = smooth(gy - y0)
            for (x in 0 until side) {
                val gx = x / spacing
                val x0 = gx.toInt()
                val fx = smooth(gx - x0)
                val i = y0 * points + x0
                val top = lattice[i] + (lattice[i + 1] - lattice[i]) * fx
                val bottom = lattice[i + points] + (lattice[i + points + 1] - lattice[i + points]) * fx
                sum[y * side + x] += weight * (top + (bottom - top) * fy)
            }
        }
        spacing /= 2
        weight /= 2
    }
    var low = sum[0]
    var high = sum[0]
    for (v in sum) {
        if (v < low) low = v
        if (v > high) high = v
    }
    val range = if (high > low) high - low else 1f
    for (i in sum.indices) sum[i] = (sum[i] - low) / range
    return sum
}

private fun smooth(t: Float): Float = t * t * (3 - 2 * t)

/** Step 1 of spec 2.11: noise, lowered away from the centre so that there is a sea border. */
internal fun heightField(side: Int, rng: Rng): FloatArray {
    val height = valueNoise(side, side / GenerationRates.HEIGHT_WAVES, GenerationRates.OCTAVES, rng)
    val half = side / 2f
    for (y in 0 until side) {
        for (x in 0 until side) {
            val dx = (x + 0.5f - half) / half
            val dy = (y + 0.5f - half) / half
            height[y * side + x] -= GenerationRates.BORDER_DROP * (dx * dx + dy * dy)
        }
    }
    return height
}
