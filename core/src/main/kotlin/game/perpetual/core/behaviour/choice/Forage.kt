package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * What grows or lies about that can be eaten (spec 4.3): the instinct `eat` when there is no store to eat from. In a day somebody
 * goes through up to 50 biomass within 3 tiles of where they stand, the best plants first. 4 biomass of every plant stays on its
 * tile, so that it grows again.
 */
internal class Forage {
    /** Ids of the plants with something edible, the best first, and the food that a day at 50 biomass or more gives. */
    private var plants = IntArray(0)
    private var worth = FloatArray(0)
    private var kinds = 0

    /** By group: the [LISTED] best tiles that can be gathered from home, looked for once a day, and how often one was asked for. */
    private var townTiles = IntArray(0)
    private var townUses = IntArray(0)

    /** By tile of the list: where somebody from home stands to gather it, looked for when it is first asked. */
    private var townPlaces = IntArray(0)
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
            val food = BehaviourRates.FORAGED * species.edible / BehaviourRates.FORAGE_EDIBLE
            var at = kinds++
            while (at > 0 && worth[at - 1] < food) {
                plants[at] = plants[at - 1]
                worth[at] = worth[--at]
            }
            plants[at] = species.id
            worth[at] = food
        }
        if (townUses.size < groups) {
            townTiles = IntArray(groups * 2 * LISTED)
            townPlaces = IntArray(groups * 2 * LISTED)
            townUses = IntArray(groups * 2)
        }
        townUses.fill(0, 0, groups)
    }

    /**
     * The best tile within 3 of this person. If a day here gives little and they are a member of a settlement and near home, it is the
     * best that can be gathered from the ground within 5 tiles of home. -1 if nothing is worth the day. They stay with the tile they
     * [kept] while it is still good.
     */
    fun find(s: SimState, day: Day, slot: Int, kept: TileIndex): TileIndex {
        val here = s.humans.tile[slot]
        val isNear = kept >= 0 && distance(s.world.side, here, kept) <= BehaviourRates.FORAGE_RANGE
        if (isNear && foodAt(s, kept) >= BehaviourRates.GOOD_FORAGE) return kept
        val group = day.groupOf[slot]
        val home = if (group < 0) -1 else day.town(group).home
        val close = home >= 0 && distance(s.world.side, here, home) <= BehaviourRates.HOME_RANGE
        val near = best(s, here)
        val food = dayAt(s, here, near)
        if (!close || food >= BehaviourRates.GOOD_FORAGE) return if (food >= BehaviourRates.LEAST_FORAGED) near else -1
        val uses = townUses[group]++
        if (uses == 0) listTown(s, group, home)
        val turn = group * LISTED + uses / BehaviourRates.FORAGERS_A_TILE % LISTED
        val wide = townTiles[turn]
        val there = if (wide < 0) 0f else dayAt(s, standFor(s, wide, here, home, group), wide)
        return if (maxOf(food, there) < BehaviourRates.LEAST_FORAGED) {
            -1
        } else if (there > food) {
            wide
        } else {
            near
        }
    }

    /**
     * Where somebody at [from] goes to gather [food] and be within 5 tiles of [home]: nowhere if they can from where they are. Whoever
     * strays further from home than that is out of reach of its water. It is the food itself if home has no place for it.
     */
    fun standFor(s: SimState, food: TileIndex, from: TileIndex, home: TileIndex, group: Int): TileIndex {
        val side = s.world.side
        val isPlace = distance(side, from, food) <= BehaviourRates.FORAGE_RANGE && distance(side, from, home) <= BehaviourRates.HOME_RANGE
        if (isPlace && !isInWater(s, from)) return from
        if (townUses[group] > 0) {
            for (i in group * LISTED until (group + 1) * LISTED) {
                if (townTiles[i] != food) continue
                if (townPlaces[i] == UNKNOWN) townPlaces[i] = place(s, home, food)
                return townPlaces[i]
            }
        }
        return place(s, home, food)
    }

    private fun place(s: SimState, home: TileIndex, food: TileIndex): TileIndex {
        val stand = ground.standFor(s, home, food)
        return if (stand < 0) food else stand
    }

    /** Whether a day of gathering here gives this person clearly more than the day costs them. */
    fun isGoodAround(s: SimState, slot: Int, output: Float): Boolean =
        output * s.humans.tile[slot].let { dayAt(s, it, best(s, it)) } >= BehaviourRates.GOOD_FORAGE

    /**
     * Takes up to [most] food around [here] in a day of this [output], from [tile] as far as it goes, and returns what it was. What the
     * dead have left lies in one place; plants are picked within 3 tiles.
     */
    fun gather(s: SimState, here: TileIndex, tile: TileIndex, output: Float, most: Float, rng: Rng): Float {
        val takeable = takeableAround(s, here)
        val grown = minOf(plantsAround(s, here), takeable)
        val carrion = carrionFood(s, tile)
        if (carrion > grown) {
            val food = minOf(most, carrion * output)
            s.world.carrion[tile] = maxOf(0, (s.world.carrion[tile].toInt() and 0xFF) - byChance(rng, food)).toByte()
            return food
        }
        val food = minOf(most, grown * output, takeable)
        var left = byChance(rng, food * BehaviourRates.BIOMASS_PER_FOOD)
        var from = tile
        while (left > 0 && from >= 0) {
            val plant = bestPlant(s, from)
            if (plant >= 0) {
                val at = from * Limits.MAX_PLANT_SPECIES + plants[plant]
                val taken = minOf(left, s.plants[at].toInt() - BehaviourRates.LEFT_STANDING)
                s.plants[at] = (s.plants[at] - taken).toByte()
                left -= taken
            }
            if (left > 0) from = bestGrown(s, here)
        }
        return food
    }

    /**
     * The most food that anyone gets from the plants within 3 tiles of [here] in a day: half of the biomass that can be taken (spec
     * 4.3), counted only as far as anyone could take it.
     */
    private fun takeableAround(s: SimState, here: TileIndex): Float {
        var spare = 0
        for (i in 0 until kinds) {
            val plant = plants[i]
            forTilesNear(s.world.side, here, BehaviourRates.FORAGE_RANGE) { t ->
                spare += maxOf(0, s.plants[t * Limits.MAX_PLANT_SPECIES + plant] - BehaviourRates.LEFT_STANDING)
                if (spare >= ENOUGH_SPARE) return spare / BehaviourRates.BIOMASS_PER_FOOD
            }
        }
        return spare / BehaviourRates.BIOMASS_PER_FOOD
    }

    /** The food that this person may expect of a day of gathering at [tile], which [find] gave. */
    fun expected(s: SimState, slot: Int, day: Day, tile: TileIndex): Float {
        val here = s.humans.tile[slot]
        val group = day.groupOf[slot]
        val stand = if (group < 0) here else standFor(s, tile, here, day.town(group).home, group)
        return dayAt(s, stand, tile) * outputOf(s, slot, day, physical = true)
    }

    /** The most that a day of gathering gives a grown person anywhere in this world, before what they manage of a day (4.7). */
    fun most(): Float = maxOf(BehaviourRates.CARRION_A_DAY, if (kinds == 0) 0f else worth[0])

    /** The food that a grown person gets in a day around [here], where [best] is the best tile. */
    private fun dayAt(s: SimState, here: TileIndex, best: TileIndex): Float {
        if (best < 0) return 0f
        return maxOf(carrionFood(s, best), minOf(plantsAround(s, here), takeableAround(s, here)))
    }

    /** The food that 50 biomass of the best plants within 3 tiles of [here] give, or as much of it as there is. */
    private fun plantsAround(s: SimState, here: TileIndex): Float {
        var room = BehaviourRates.FORAGE_BIOMASS
        var food = 0f
        for (i in 0 until kinds) {
            val plant = plants[i]
            forTilesNear(s.world.side, here, BehaviourRates.FORAGE_RANGE) { t ->
                val biomass = minOf(room, s.plants[t * Limits.MAX_PLANT_SPECIES + plant].toFloat())
                food += biomass / BehaviourRates.FORAGE_BIOMASS * worth[i]
                room -= biomass
                if (room <= 0f) return food
            }
        }
        return food
    }

    /** The food that the best plant or the dead on [tile] give in a day, 0 for no tile. */
    private fun foodAt(s: SimState, tile: TileIndex): Float = if (tile < 0) 0f else maxOf(carrionFood(s, tile), plantFood(s, tile))

    /** Lists the best tiles that can be gathered from [home], the best first, -1 where there are no more. */
    private fun listTown(s: SimState, group: Int, home: TileIndex) {
        val first = group * LISTED
        townTiles.fill(-1, first, first + LISTED)
        townPlaces.fill(UNKNOWN, first, first + LISTED)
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

    /** The best tile within 3 of [centre], -1 if there is nothing on any. */
    private fun best(s: SimState, centre: TileIndex): TileIndex = bestBy(s.world.side, centre) { foodAt(s, it) }

    private fun bestGrown(s: SimState, centre: TileIndex): TileIndex = bestBy(s.world.side, centre) { plantFood(s, it) }

    private inline fun bestBy(side: Int, centre: TileIndex, foodOn: (TileIndex) -> Float): TileIndex {
        var best = -1
        var most = 0f
        forTilesNear(side, centre, BehaviourRates.FORAGE_RANGE) { t ->
            val food = foodOn(t)
            // A little less for each step, so that people do not cross each other's way for nothing
            val value = food - NEARER * distance(side, t, centre)
            if (food > 0f && (best < 0 || value > most)) {
                most = value
                best = t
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
            if (biomass <= BehaviourRates.LEFT_STANDING) continue
            val food = minOf(BehaviourRates.FORAGE_BIOMASS, biomass.toFloat()) * worth[i]
            if (food > most) {
                most = food
                best = i
            }
        }
        return best
    }

    private fun plantFood(s: SimState, tile: TileIndex): Float {
        val plant = bestPlant(s, tile)
        if (plant < 0) return 0f
        return minOf(1f, s.plants[tile * Limits.MAX_PLANT_SPECIES + plants[plant]] / BehaviourRates.FORAGE_BIOMASS) * worth[plant]
    }

    private fun carrionFood(s: SimState, tile: TileIndex): Float =
        minOf(BehaviourRates.CARRION_A_DAY, (s.world.carrion[tile].toInt() and 0xFF).toFloat())

    private companion object {
        const val NEARER = 0.01f

        /** More biomass than anyone gathers in a day. The count of what can be taken stops there. */
        const val ENOUGH_SPARE = 20
        const val LISTED = 12
        const val UNKNOWN = -2
    }
}

/** [value] as a whole number, rounded up with the chance of its fraction. */
internal fun byChance(rng: Rng, value: Float): Int {
    val whole = value.toInt()
    return if (rng.chance(value - whole)) whole + 1 else whole
}
