package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** The biomass on a tile of the plants that [counts], by species id. */
internal inline fun biomass(s: SimState, t: TileIndex, counts: (Int) -> Boolean): Int {
    var sum = 0
    for (i in 0 until s.plantSpecies.size) if (counts(i)) sum += s.plants[t * Limits.MAX_PLANT_SPECIES + i]
    return sum
}

/** The units of food, wood or fibre that can be taken from these plants on a tile. */
internal inline fun unitsOn(s: SimState, t: TileIndex, counts: (Int) -> Boolean): Float {
    var units = 0f
    for (i in 0 until s.plantSpecies.size) {
        if (!counts(i)) continue
        units += maxOf(0, s.plants[t * Limits.MAX_PLANT_SPECIES + i] - LifeModeRates.STUBBLE) / LifeModeRates.BIOMASS_PER_UNIT
    }
    return units
}

/** Takes up to [most] units from these plants on a tile, at 2 biomass each, and returns how many. A little is left to grow. */
internal inline fun pick(s: SimState, t: TileIndex, most: Float, counts: (Int) -> Boolean): Float {
    var left = most
    for (i in 0 until s.plantSpecies.size) {
        if (left <= 0f || !counts(i)) continue
        val at = t * Limits.MAX_PLANT_SPECIES + i
        val spare = s.plants[at] - LifeModeRates.STUBBLE
        if (spare <= 0) continue
        val units = minOf(left, spare / LifeModeRates.BIOMASS_PER_UNIT)
        val eaten = StrictMath.ceil((units * LifeModeRates.BIOMASS_PER_UNIT).toDouble()).toInt()
        s.plants[at] = (s.plants[at] - eaten).toByte()
        left -= units
    }
    return most - left
}
