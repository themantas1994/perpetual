package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** What grows or lies about that can be eaten (spec 4.3): the instinct `eat` when there is no store to eat from. */
internal class Forage {
    /** Ids of the plants with something edible, and the food that a day at 50 biomass or more gives. */
    private var plants = IntArray(0)
    private var worth = FloatArray(0)
    private var kinds = 0

    /** By group: the best tile near home, and how often it was given today. */
    private var townTile = IntArray(0)
    private var townUses = IntArray(0)

    /** By tile: the number of the last walk around a home from which it can be gathered. A new number makes all of it old. */
    private var gathered = IntArray(0)
    private var walked = IntArray(0)
    private var walk = 0
    private val queue = IntArray((2 * BehaviourRates.HOME_RANGE + 1) * (2 * BehaviourRates.HOME_RANGE + 1))

    fun beginDay(s: SimState, groups: Int) {
        if (plants.size < s.plantSpecies.size) {
            plants = IntArray(Limits.MAX_PLANT_SPECIES)
            worth = FloatArray(Limits.MAX_PLANT_SPECIES)
        }
        kinds = 0
        for (i in s.plantSpecies.indices) {
            val species = s.plantSpecies[i]
            if (species.edible <= 0) continue
            plants[kinds] = species.id
            worth[kinds++] = BehaviourRates.FORAGED * species.edible / BehaviourRates.FORAGE_EDIBLE
        }
        if (townTile.size < groups) {
            townTile = IntArray(groups * 2)
            townUses = IntArray(groups * 2)
        }
        townUses.fill(0, 0, groups)
        if (gathered.size != s.world.tiles) {
            gathered = IntArray(s.world.tiles)
            walked = IntArray(s.world.tiles)
            walk = 0
        }
    }

    /**
     * The tile within 3 of this person that gives most, the nearest among equals. If little is left around a member of a settlement
     * who is near home, it is the best that can be gathered from the ground within 5 tiles of home. -1 if nothing is worth the day.
     */
    fun find(s: SimState, day: Day, slot: Int): TileIndex {
        val here = s.humans.tile[slot]
        val group = day.groupOf[slot]
        val home = if (group < 0) -1 else day.town(group).home
        val close = home >= 0 && distance(s.world.side, here, home) <= BehaviourRates.HOME_RANGE
        val near = best(s, here, BehaviourRates.FORAGE_RANGE, 0)
        if (!close ||
            foodAt(s, near) >= BehaviourRates.GOOD_FORAGE
        ) {
            return if (foodAt(s, near) >= BehaviourRates.LEAST_FORAGED) near else -1
        }
        if (townUses[group]++ % BehaviourRates.FORAGERS_A_TILE == 0) {
            walkAround(s, home)
            townTile[group] = best(s, home, BehaviourRates.HOME_RANGE + BehaviourRates.FORAGE_RANGE, walk)
        }
        val wide = townTile[group]
        val chosen = if (foodAt(s, wide) > foodAt(s, near)) wide else near
        return if (foodAt(s, chosen) >= BehaviourRates.LEAST_FORAGED) chosen else -1
    }

    /** Whether a day of gathering here gives more than a day costs. */
    fun isGoodAround(s: SimState, slot: Int): Boolean =
        foodAt(s, best(s, s.humans.tile[slot], BehaviourRates.FORAGE_RANGE, 0)) >= BehaviourRates.GOOD_FORAGE

    /** Takes up to [most] food from [tile] in a day of this [output], and returns what it was. */
    fun gather(s: SimState, tile: TileIndex, output: Float, most: Float, rng: Rng): Float {
        val plant = bestPlant(s, tile)
        val grown = if (plant < 0) 0f else plantFood(s, tile, plant)
        val carrion = carrionFood(s, tile)
        if (carrion > grown) {
            val food = minOf(most, carrion * output)
            s.world.carrion[tile] = maxOf(0, (s.world.carrion[tile].toInt() and 0xFF) - byChance(rng, food)).toByte()
            return food
        }
        if (plant < 0) return 0f
        val at = tile * Limits.MAX_PLANT_SPECIES + plants[plant]
        val food = minOf(most, grown * output, s.plants[at] / BehaviourRates.BIOMASS_PER_FOOD)
        s.plants[at] = maxOf(0, s.plants[at] - byChance(rng, food * BehaviourRates.BIOMASS_PER_FOOD)).toByte()
        return food
    }

    /** The food that a grown person gets from [tile] in a day, 0 for no tile. */
    fun foodAt(s: SimState, tile: TileIndex): Float {
        if (tile < 0) return 0f
        val plant = bestPlant(s, tile)
        return maxOf(carrionFood(s, tile), if (plant < 0) 0f else plantFood(s, tile, plant))
    }

    /** Marks what can be gathered by someone who walks over dry land and bridges within 5 tiles of [home]. */
    private fun walkAround(s: SimState, home: TileIndex) {
        val side = s.world.side
        walk++
        walked[home] = walk
        queue[0] = home
        var next = 0
        var met = 1
        while (next < met) {
            val here = queue[next++]
            forTilesNear(side, here, BehaviourRates.FORAGE_RANGE) { gathered[it] = walk }
            forTilesNear(side, here, 1) { t ->
                if (walked[t] != walk && distance(side, t, home) <= BehaviourRates.HOME_RANGE && isStepOnFoot(s, here, t)) {
                    walked[t] = walk
                    queue[met++] = t
                }
            }
        }
    }

    /** The best tile within [range] of [centre], of those that the walk with the number [only] can gather, or of all if that is 0. */
    private fun best(s: SimState, centre: TileIndex, range: Int, only: Int): TileIndex {
        val side = s.world.side
        var best = -1
        var most = 0f
        for (y in maxOf(0, centre / side - range)..minOf(side - 1, centre / side + range)) {
            for (x in maxOf(0, centre % side - range)..minOf(side - 1, centre % side + range)) {
                val t = y * side + x
                if (only > 0 && gathered[t] != only) continue
                val food = foodAt(s, t)
                if (food == 0f) continue
                // A little less for each step, so that people do not cross each other's way for nothing
                val value = food - NEARER * distance(side, t, centre)
                if (value > most) {
                    most = value
                    best = t
                }
            }
        }
        return best
    }

    /** The position in [plants] of the plant that gives most here, -1 for none. */
    private fun bestPlant(s: SimState, tile: TileIndex): Int {
        val first = tile * Limits.MAX_PLANT_SPECIES
        var best = -1
        var most = 0f
        for (i in 0 until kinds) {
            val biomass = s.plants[first + plants[i]]
            if (biomass <= 0) continue
            val food = minOf(BehaviourRates.FORAGE_BIOMASS, biomass.toFloat()) * worth[i]
            if (food > most) {
                most = food
                best = i
            }
        }
        return best
    }

    private fun plantFood(s: SimState, tile: TileIndex, plant: Int): Float =
        minOf(1f, s.plants[tile * Limits.MAX_PLANT_SPECIES + plants[plant]] / BehaviourRates.FORAGE_BIOMASS) * worth[plant]

    private fun carrionFood(s: SimState, tile: TileIndex): Float =
        minOf(BehaviourRates.CARRION_A_DAY, (s.world.carrion[tile].toInt() and 0xFF).toFloat())

    private companion object {
        const val NEARER = 0.01f
    }
}

/** [value] as a whole number, rounded up with the chance of its fraction. */
internal fun byChance(rng: Rng, value: Float): Int {
    val whole = value.toInt()
    return if (rng.chance(value - whole)) whole + 1 else whole
}
