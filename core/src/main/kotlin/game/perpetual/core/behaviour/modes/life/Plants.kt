package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** The species that give food, wood or fibre, listed once a day so that a look at a tile passes over the others. */
internal class PlantLists(private val tally: Tally) {
    private var day = 0
    private var known = -1

    private val food = Species()
    private val timber = Species()
    private val cloth = Species()

    class Species {
        val ids = IntArray(Limits.MAX_PLANT_SPECIES)
        var count = 0

        fun add(id: Int) {
            ids[count++] = id
        }
    }

    fun edible(s: SimState): Species = food.also { read(s) }

    fun woody(s: SimState): Species = timber.also { read(s) }

    fun fibrous(s: SimState): Species = cloth.also { read(s) }

    private fun read(s: SimState) {
        if (day == tally.day && known == s.plantSpecies.size) return
        day = tally.day
        known = s.plantSpecies.size
        food.count = 0
        timber.count = 0
        cloth.count = 0
        for (i in 0 until s.plantSpecies.size) {
            val plant = s.plantSpecies[i]
            if (plant.edible >= LifeModeRates.EDIBLE_PLANT) food.add(i)
            if (plant.woody >= LifeModeRates.TIMBER_PLANT) timber.add(i)
            if (plant.fibre >= LifeModeRates.TIMBER_PLANT) cloth.add(i)
        }
    }
}

/** The biomass of these plants on a tile. */
internal fun biomass(s: SimState, t: TileIndex, plants: PlantLists.Species): Int {
    var sum = 0
    for (i in 0 until plants.count) sum += s.plants[t * Limits.MAX_PLANT_SPECIES + plants.ids[i]]
    return sum
}

/** The units of food, wood or fibre that can be taken from these plants on a tile. */
internal fun unitsOn(s: SimState, t: TileIndex, plants: PlantLists.Species): Float {
    var units = 0f
    for (i in 0 until plants.count) {
        units += maxOf(0, s.plants[t * Limits.MAX_PLANT_SPECIES + plants.ids[i]] - LifeModeRates.STUBBLE) /
            LifeModeRates.BIOMASS_PER_UNIT
    }
    return units
}

/** Takes up to [most] units from these plants on a tile, at 2 biomass each, and returns how many. A little is left to grow. */
internal fun pick(s: SimState, t: TileIndex, most: Float, plants: PlantLists.Species): Float {
    var left = most
    for (i in 0 until plants.count) {
        if (left <= 0f) break
        val at = t * Limits.MAX_PLANT_SPECIES + plants.ids[i]
        val spare = s.plants[at] - LifeModeRates.STUBBLE
        if (spare <= 0) continue
        val units = minOf(left, spare / LifeModeRates.BIOMASS_PER_UNIT)
        val eaten = StrictMath.ceil((units * LifeModeRates.BIOMASS_PER_UNIT).toDouble()).toInt()
        s.plants[at] = (s.plants[at] - eaten).toByte()
        left -= units
    }
    return most - left
}
