package game.perpetual.core.world

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.World
import kotlin.math.abs

private const val LOAM = 0
private const val BLACK_SOIL = 1
private const val SAND = 2
private const val CLAY = 3
private const val PEAT = 4
private const val GRAVEL = 5
private const val LIMESTONE = 6
private const val GRANITE = 7
private const val BASALT = 8

/** Step 4 of spec 2.11. Land under water gets a material too, which shows when the water is taken off. */
internal fun baseLand(world: World, height: FloatArray, rng: Rng) {
    val side = world.side
    val wetness = valueNoise(side, side / GenerationRates.WETNESS_WAVES, GenerationRates.OCTAVES, rng)
    val rockKind = valueNoise(side, side / GenerationRates.ROCK_KIND_WAVES, GenerationRates.OCTAVES, rng)
    val kinds = Array(world.tiles) { world.body(world.water[it].toInt() and 0xFF)?.kind }
    val toSea = distances(side) { kinds[it] == WaterKind.SEA }
    val toFresh = distances(side) { kinds[it] == WaterKind.RIVER || kinds[it] == WaterKind.LAKE }
    val toWater = distances(side) { kinds[it] != null }

    for (t in 0 until world.tiles) {
        val near = 1f - minOf(toWater[t], GenerationRates.NEAR_WATER_REACH) / GenerationRates.NEAR_WATER_REACH.toFloat()
        val wet = minOf(1f, wetness[t] + GenerationRates.NEAR_WATER_WETNESS * near)
        val material = when {
            height[t] > GenerationRates.MOUNTAIN_ABOVE -> if (rockKind[t] > GenerationRates.BASALT_ABOVE) BASALT else GRANITE

            height[t] > GenerationRates.HILL_ABOVE -> if (rockKind[t] > GenerationRates.GRAVEL_ABOVE) GRAVEL else LIMESTONE

            toSea[t] <= GenerationRates.SEA_SHORE -> SAND

            toFresh[t] <= GenerationRates.FRESH_SHORE -> {
                val draw = rng.float()
                when {
                    draw < GenerationRates.CLAY_SHARE -> CLAY
                    draw < GenerationRates.CLAY_SHARE + GenerationRates.BLACK_SOIL_SHARE -> BLACK_SOIL
                    else -> LOAM
                }
            }

            wet > GenerationRates.PEAT_ABOVE -> PEAT

            wet < GenerationRates.SAND_BELOW -> SAND

            else -> LOAM
        }
        world.material[t] = material.toByte()
    }
}

/** A draw from a Poisson distribution with this [mean], by Knuth's method. */
internal fun poisson(mean: Float, rng: Rng): Int {
    val limit = StrictMath.exp(-mean.toDouble())
    var product = rng.float().toDouble()
    var count = 0
    while (product > limit) {
        product *= rng.float()
        count++
    }
    return count
}

/** Step 5 of spec 2.11: patches of the special rocks, on land. */
internal fun placeRocks(world: World, height: FloatArray, richness: Float, rng: Rng) {
    val land = (0 until world.tiles).filter { world.water[it] == 0.toByte() }.toIntArray()
    if (land.isEmpty()) return
    val high = land.filter { height[it] > GenerationRates.HIGH_ABOVE }.toIntArray()
    val low = land.filter { height[it] <= GenerationRates.HIGH_ABOVE }.toIntArray()
    val scale = world.side / GenerationRates.ROCK_REFERENCE_SIDE
    for ((index, mean) in GenerationRates.PATCHES.withIndex()) {
        val material = GenerationRates.FIRST_SPECIAL + index
        val preferred = if (material in GenerationRates.LOWLAND) low else high
        repeat(poisson(mean * scale * scale * richness, rng)) {
            val from = if (preferred.isNotEmpty() && rng.chance(GenerationRates.PREFERENCE)) preferred else land
            blob(world, from[rng.int(from.size)], material, rng)
        }
    }
}

/** A round patch with a ragged rim, of radius 1 to 4. */
private fun blob(world: World, centre: Int, material: Int, rng: Rng) {
    val side = world.side
    val radius = 1 + rng.int(GenerationRates.PATCH_RADIUS_MAX)
    val cx = centre % side
    val cy = centre / side
    for (y in maxOf(0, cy - radius)..minOf(side - 1, cy + radius)) {
        for (x in maxOf(0, cx - radius)..minOf(side - 1, cx + radius)) {
            val dx = abs(x - cx)
            val dy = abs(y - cy)
            val reach = radius - 1 + rng.float()
            val t = y * side + x
            val inside = dx * dx + dy * dy <= reach * reach || t == centre
            if (inside && world.water[t] == 0.toByte()) world.material[t] = material.toByte()
        }
    }
}
