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

    /** By group: the [LISTED] best tiles that can be gathered from home, looked for once a day, and how often one was asked for. */
    private var townTiles = IntArray(0)
    private var townUses = IntArray(0)
    private val listed = FloatArray(LISTED)

    private val ground = HomeGround()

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
        if (townUses.size < groups) {
            townTiles = IntArray(groups * 2 * LISTED)
            townUses = IntArray(groups * 2)
        }
        townUses.fill(0, 0, groups)
    }

    /**
     * The tile within 3 of this person that gives most, the nearest among equals. If little is left around a member of a settlement
     * who is near home, it is the best that can be gathered from the ground within 5 tiles of home. -1 if nothing is worth the day.
     * They stay with the tile they [kept] while it is still good.
     */
    fun find(s: SimState, day: Day, slot: Int, kept: TileIndex): TileIndex {
        val here = s.humans.tile[slot]
        val isNear = kept >= 0 && distance(s.world.side, here, kept) <= BehaviourRates.FORAGE_RANGE
        if (isNear && foodAt(s, kept) >= BehaviourRates.GOOD_FORAGE) return kept
        val group = day.groupOf[slot]
        val home = if (group < 0) -1 else day.town(group).home
        val close = home >= 0 && distance(s.world.side, here, home) <= BehaviourRates.HOME_RANGE
        val near = best(s, here, BehaviourRates.FORAGE_RANGE)
        if (!close ||
            foodAt(s, near) >= BehaviourRates.GOOD_FORAGE
        ) {
            return if (foodAt(s, near) >= BehaviourRates.LEAST_FORAGED) near else -1
        }
        val uses = townUses[group]++
        if (uses == 0) listTown(s, group, home)
        val wide = townTiles[group * LISTED + uses / BehaviourRates.FORAGERS_A_TILE % LISTED]
        val chosen = if (foodAt(s, wide) > foodAt(s, near)) wide else near
        return if (foodAt(s, chosen) >= BehaviourRates.LEAST_FORAGED) chosen else -1
    }

    /**
     * The nearest tile to [from] that is within 3 of the [food] and within 5 of [home], or the food itself if there is none to stand on.
     * Whoever strays further from home than that is out of reach of its water.
     */
    fun standFor(s: SimState, food: TileIndex, from: TileIndex, home: TileIndex): TileIndex {
        val side = s.world.side
        val x = nearest(from % side, food % side, home % side, side)
        val y = nearest(from / side, food / side, home / side, side)
        if (x < 0 || y < 0) return food
        val t = y * side + x
        return if (isInWater(s, t) || s.world.fireDays[t] > 0 || s.world.floodDays[t] > 0) food else t
    }

    /** The place nearest to [from] on a line that is within 3 of [food] and 5 of [home], -1 if there is none. */
    private fun nearest(from: Int, food: Int, home: Int, side: Int): Int {
        val low = maxOf(0, food - BehaviourRates.FORAGE_RANGE, home - BehaviourRates.HOME_RANGE)
        val high = minOf(side - 1, food + BehaviourRates.FORAGE_RANGE, home + BehaviourRates.HOME_RANGE)
        return if (low > high) -1 else from.coerceIn(low, high)
    }

    /** Whether a day of gathering here gives this person clearly more than the day costs them. */
    fun isGoodAround(s: SimState, slot: Int, output: Float): Boolean =
        output * foodAt(s, best(s, s.humans.tile[slot], BehaviourRates.FORAGE_RANGE)) >= BehaviourRates.GOOD_FORAGE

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

    /** Lists the best tiles that can be gathered from [home], the best first, -1 where there are no more. */
    private fun listTown(s: SimState, group: Int, home: TileIndex) {
        val first = group * LISTED
        townTiles.fill(-1, first, first + LISTED)
        listed.fill(0f)
        ground.walkAround(s, home)
        forTilesNear(s.world.side, home, HomeGround.RANGE) { t ->
            val value = if (ground.canGather(t)) foodAt(s, t) - NEARER * distance(s.world.side, t, home) else 0f
            if (value > listed[LISTED - 1]) {
                var i = LISTED - 1
                while (i > 0 && listed[i - 1] < value) {
                    listed[i] = listed[i - 1]
                    townTiles[first + i] = townTiles[first + i - 1]
                    i--
                }
                listed[i] = value
                townTiles[first + i] = t
            }
        }
    }

    /** The best tile within [range] of [centre]. */
    private fun best(s: SimState, centre: TileIndex, range: Int): TileIndex {
        val side = s.world.side
        var best = -1
        var most = 0f
        for (y in maxOf(0, centre / side - range)..minOf(side - 1, centre / side + range)) {
            for (x in maxOf(0, centre % side - range)..minOf(side - 1, centre % side + range)) {
                val t = y * side + x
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
        const val LISTED = 12
    }
}

/** [value] as a whole number, rounded up with the chance of its fraction. */
internal fun byChance(rng: Rng, value: Float): Int {
    val whole = value.toInt()
    return if (rng.chance(value - whole)) whole + 1 else whole
}
