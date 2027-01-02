package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.poisonAt

/** Looks for a good place to live (spec 4.4): fresh water within 5 tiles, much to eat, no poison, and room. */
internal class SiteSearch(private val walker: Walker) {
    /** By tile: the number of the last search that got there on foot. */
    private var reached = IntArray(0)

    /** By tile that was reached: how many tiles without water lie behind whoever comes there. */
    private var dryTiles = IntArray(0)

    /** The tiles from which to go on, in a ring, and whether a tile is in it. */
    private var queue = IntArray(0)
    private var isQueued = BooleanArray(0)
    private var search = 0
    private val ground = HomeGround()
    private val around = HomeGround()

    /** By tile: the number of the last search that got there in few enough steps. The tiles of that walk in the order they were met. */
    private var counted = IntArray(0)
    private var stepQueue = IntArray(0)

    /** The places of a search that will do, and how good they are. */
    private val places = IntArray(MOST_PLACES)
    private val values = FloatArray(MOST_PLACES)
    private val factors = FloatArray(MOST_PLACES)

    /**
     * The best place 8 to 40 tiles from [from] that can be reached over land and has fresh water, -1 if there is none that is worth
     * more than [least]. The way there has no more than [mostDry] tiles on end without water.
     */
    fun beyond(s: SimState, ctx: SimContext, from: TileIndex, least: Float = 0f, mostDry: Int = SettlementRates.DRY_TILES): TileIndex {
        // Those who leave water behind need more of it on the way. Those who have none cannot be choosers
        val limit = if (isWet(ctx, from)) mostDry else Int.MAX_VALUE
        walkAround(s, ctx, from, limit)
        countSteps(s, from)
        val side = s.world.side
        val range = SettlementRates.FURTHEST_SITE
        var found = 0
        for (y in from / side - range..from / side + range step SettlementRates.SITE_STEP) {
            for (x in from % side - range..from % side + range step SettlementRates.SITE_STEP) {
                if (x !in 0 until side || y !in 0 until side) continue
                val t = y * side + x
                val away = distance(side, from, t)
                if (away < SettlementRates.NEAREST_SITE || reached[t] != search || counted[t] != search || !isFree(s, t, from)) continue
                if (!isWet(ctx, t)) continue
                add(s, found++, t, conditions(s, ctx, t) * (1 - SettlementRates.FAR_LOSS * away / range))
            }
        }
        // Land that is joined may still be behind a bay that nobody finds the way round
        return bestOf(s, ctx, found, least) { place -> walker.leadsOnFoot(s, from, place, ctx, limit) }
    }

    /**
     * The best of the first [found] places. The first look counted all food nearby; the few that did best are looked at again for what
     * can be gathered there on foot. -1 if none passes the [test] and is worth more than [least].
     *
     * A place that fails the test is not one of those few, or eight good places that nobody can walk to would hide all others.
     */
    private inline fun bestOf(s: SimState, ctx: SimContext, found: Int, least: Float, test: (TileIndex) -> Boolean): TileIndex {
        var best = -1
        var most = least
        var tried = 0
        repeat(SettlementRates.WAYS_TRIED) {
            var next = -1
            for (i in 0 until found) if (values[i] > 0f && (next < 0 || values[i] > values[next])) next = i
            if (next < 0) return best
            val place = places[next]
            // Even where nothing grows people have to be somewhere
            val value = (1 + gathered(s, place)) * factors[next]
            values[next] = 0f
            if (value > most) {
                if (!test(place)) return@repeat
                most = value
                best = place
            }
            if (++tried == SettlementRates.SITES_TRIED) return best
        }
        return best
    }

    /** The best place within [range] of [from] for people who are there already: by the water if there is any, else where they are. */
    fun near(s: SimState, ctx: SimContext, from: TileIndex, range: Int): TileIndex {
        var found = 0
        around.walkAround(s, from)
        forTilesNear(s.world.side, from, range) { t ->
            if (isGround(s, t) && found < MOST_PLACES && around.wasWalked(t)) {
                val wet = isWet(ctx, t)
                add(s, found++, t, conditions(s, ctx, t) * if (wet) WATER_WORTH else 1f)
            }
        }
        val best = bestOf(s, ctx, found, 0f) { walker.leadsOnFoot(s, from, it, ctx, Int.MAX_VALUE) }
        return if (best < 0) from else best
    }

    /** What can be eaten within 5 tiles of the home [t] and be gathered on foot, each plant counted by how good it is to eat. */
    fun edibleNear(s: SimState, t: TileIndex): Float = gathered(s, t, BehaviourRates.HOME_RANGE)

    /** How much there is to live on around the home [t], of what people there can gather. */
    fun livelihood(s: SimState, ctx: SimContext, t: TileIndex): Float = gathered(s, t) * conditions(s, ctx, t)

    /** Notes a place and what the first look at the food around it says. */
    private fun add(s: SimState, i: Int, t: TileIndex, factor: Float) {
        places[i] = t
        factors[i] = factor
        values[i] = (1 + forageNear(s, t)) * factor
    }

    /** The food that can be gathered on foot from the home [t]. */
    private fun gathered(s: SimState, t: TileIndex, range: Int = HomeGround.RANGE): Float {
        ground.walkAround(s, t)
        var sum = 0f
        forTilesNear(s.world.side, t, range) { if (ground.canGather(it)) sum += forageAt(s, it) }
        return sum
    }

    /** The food within 5 tiles, from a look at every other tile of every other row: enough to tell the few places that are worth more. */
    private fun forageNear(s: SimState, centre: TileIndex): Float {
        val side = s.world.side
        val range = BehaviourRates.HOME_RANGE
        var sum = 0f
        for (y in centre / side - range..centre / side + range step 2) {
            for (x in centre % side - range..centre % side + range step 2) {
                if (x in 0 until side && y in 0 until side) sum += forageAt(s, y * side + x)
            }
        }
        return sum
    }

    /** What can be eaten on a tile, each plant counted by how good it is to eat. */
    private fun forageAt(s: SimState, t: TileIndex): Float {
        val first = t * Limits.MAX_PLANT_SPECIES
        var sum = 0f
        for (i in s.plantSpecies.indices) {
            val species = s.plantSpecies[i]
            if (species.edible > 0) sum += maxOf(0, s.plants[first + species.id] - BehaviourRates.LEFT_STANDING) * species.edible / 10
        }
        return sum
    }

    /** What the ground, the stuff and the climate of a place make of the food there. */
    private fun conditions(s: SimState, ctx: SimContext, t: TileIndex): Float {
        var value = 1 - poisonAt(s, t) / 10
        if (ctx.resources.distance(ResourceTag.WOOD, t) <= BehaviourRates.HOME_RANGE) value *= 1 + SettlementRates.WOOD_GAIN
        if (ctx.resources.distance(ResourceTag.STONE, t) <= BehaviourRates.HOME_RANGE) value *= 1 + SettlementRates.STONE_GAIN
        val warmth = effectiveWarmth(s, t)
        // Clothes and a hearth help against cold. Heat kills whoever stays
        if (warmth > SettlementRates.HOTTEST) return 0f
        val off = maxOf(0f, SettlementRates.WARM_FROM - warmth) + maxOf(0f, warmth - SettlementRates.WARM_TO)
        return value * maxOf(0f, 1 - SettlementRates.COLD_LOSS * off)
    }

    /** Dry, safe and soft ground without a site, and not on the doorstep of another settlement than the one at [from]. */
    private fun isFree(s: SimState, t: TileIndex, from: TileIndex): Boolean {
        if (!isGround(s, t) || s.world.siteType[t].toInt() != 0) return false
        for (i in s.settlements.indices) {
            val home = s.settlements[i].home
            if (home != from && distance(s.world.side, t, home) < SettlementRates.NEAREST_SITE) return false
        }
        return true
    }

    private fun isGround(s: SimState, t: TileIndex): Boolean {
        val world = s.world
        return world.water[t].toInt() == 0 &&
            world.fireDays[t].toInt() == 0 &&
            world.floodDays[t].toInt() == 0 &&
            world.materials[world.material[t].toInt() and 0xFF].hardness < BehaviourRates.HARD_GROUND &&
            poisonAt(s, t) <= SettlementRates.POISON_LIMIT
    }

    private fun isWet(ctx: SimContext, t: TileIndex): Boolean =
        ctx.resources.distance(ResourceTag.FRESH_WATER, t) <= BehaviourRates.WATER_RANGE

    /**
     * Marks all land within 40 tiles of [from] that is joined to it by a way with no more than [mostDry] tiles on end without water.
     * Rich land behind a desert would otherwise take all the tries, and people would starve beside a poorer place that they can reach.
     */
    private fun walkAround(s: SimState, ctx: SimContext, from: TileIndex, mostDry: Int) {
        val side = s.world.side
        if (reached.size != side * side) {
            reached = IntArray(side * side)
            dryTiles = IntArray(side * side)
            queue = IntArray(side * side)
            isQueued = BooleanArray(side * side)
            search = 0
        }
        search++
        reached[from] = search
        dryTiles[from] = 0
        queue[0] = from
        var next = 0
        var waiting = 1
        while (waiting > 0) {
            val here = queue[next]
            next = (next + 1) % queue.size
            waiting--
            isQueued[here] = false
            forTilesNear(side, here, 1) { t ->
                if (distance(side, from, t) > SettlementRates.FURTHEST_SITE || !isStepOnFoot(s, here, t)) return@forTilesNear
                val dry = if (isWet(ctx, t)) 0 else dryTiles[here] + 1
                // A tile is looked at again if a way with more water leads there
                if (dry > mostDry || (reached[t] == search && dryTiles[t] <= dry)) return@forTilesNear
                reached[t] = search
                dryTiles[t] = dry
                if (!isQueued[t]) {
                    isQueued[t] = true
                    queue[(next + waiting++) % queue.size] = t
                }
            }
        }
    }

    /** Marks the tiles that somebody on foot reaches from [from] in at most so many steps. */
    private fun countSteps(s: SimState, from: TileIndex) {
        val side = s.world.side
        if (counted.size != side * side) {
            counted = IntArray(side * side)
            stepQueue = IntArray(side * side)
        }
        counted[from] = search
        stepQueue[0] = from
        var next = 0
        var met = 1
        var ring = 1
        var depth = 0
        while (next < met) {
            if (next == ring) {
                ring = met
                if (++depth == SettlementRates.FURTHEST_WALK) return
            }
            val here = stepQueue[next++]
            forTilesNear(side, here, 1) { t ->
                if (counted[t] != search && isStepOnFoot(s, here, t)) {
                    counted[t] = search
                    stepQueue[met++] = t
                }
            }
        }
    }

    private companion object {
        const val WATER_WORTH = 1_000_000f
        const val ACROSS = 2 * SettlementRates.FURTHEST_SITE / SettlementRates.SITE_STEP + 1
        const val MOST_PLACES = ACROSS * ACROSS
    }
}
