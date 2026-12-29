package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.poisonAt

/** Looks for a good place to live (spec 4.4): fresh water within 5 tiles, much to eat, no poison, and room. */
internal class SiteSearch {
    /** By tile: the number of the last search that got there on foot. */
    private var reached = IntArray(0)
    private var queue = IntArray(0)
    private var search = 0

    /** The best place 8 to 40 tiles from [from] that can be reached over land, -1 if there is none with water and food. */
    fun beyond(s: SimState, ctx: SimContext, from: TileIndex): TileIndex {
        walkAround(s, from)
        val side = s.world.side
        var best = -1
        var most = 0f
        val range = SettlementRates.FURTHEST_SITE
        for (y in from / side - range..from / side + range step SettlementRates.SITE_STEP) {
            for (x in from % side - range..from % side + range step SettlementRates.SITE_STEP) {
                if (x !in 0 until side || y !in 0 until side) continue
                val t = y * side + x
                val away = distance(side, from, t)
                if (away < SettlementRates.NEAREST_SITE || reached[t] != search || !isFree(s, t, from)) continue
                if (ctx.resources.distance(ResourceTag.FRESH_WATER, t) > BehaviourRates.WATER_RANGE) continue
                val value = worth(s, ctx, t) * (1 - SettlementRates.FAR_LOSS * away / range)
                if (value > most) {
                    most = value
                    best = t
                }
            }
        }
        return best
    }

    /** The best place within [range] of [from] for people who are there already: by the water if there is any, else where they are. */
    fun near(s: SimState, ctx: SimContext, from: TileIndex, range: Int): TileIndex {
        var best = -1
        var most = -1f
        forTilesNear(s.world.side, from, range) { t ->
            if (isGround(s, t)) {
                val wet = ctx.resources.distance(ResourceTag.FRESH_WATER, t) <= BehaviourRates.WATER_RANGE
                val value = worth(s, ctx, t) + (if (wet) WATER_WORTH else 0f) - distance(s.world.side, t, from)
                if (value > most || best < 0) {
                    most = value
                    best = t
                }
            }
        }
        return if (best < 0) from else best
    }

    fun nearestLand(s: SimState, from: TileIndex, range: Int): TileIndex {
        for (away in 1..range) {
            forTilesNear(s.world.side, from, away) { if (s.world.water[it].toInt() == 0) return it }
        }
        return -1
    }

    /** What grows within 5 tiles that can be eaten, each plant counted by how good it is to eat. */
    fun edibleNear(s: SimState, centre: TileIndex): Float {
        var sum = 0f
        forTilesNear(s.world.side, centre, BehaviourRates.HOME_RANGE) { t ->
            val first = t * Limits.MAX_PLANT_SPECIES
            for (i in s.plantSpecies.indices) {
                val species = s.plantSpecies[i]
                if (species.edible > 0) sum += s.plants[first + species.id] * species.edible / 10
            }
        }
        return sum
    }

    private fun worth(s: SimState, ctx: SimContext, t: TileIndex): Float {
        var value = edibleNear(s, t) * (1 - poisonAt(s, t) / 10)
        if (ctx.resources.distance(ResourceTag.WOOD, t) <= BehaviourRates.HOME_RANGE) value *= 1 + SettlementRates.WOOD_GAIN
        if (ctx.resources.distance(ResourceTag.STONE, t) <= BehaviourRates.HOME_RANGE) value *= 1 + SettlementRates.STONE_GAIN
        val warmth = effectiveWarmth(s, t)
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

    /** Marks all land that is joined to [from] within 40 tiles of it. */
    private fun walkAround(s: SimState, from: TileIndex) {
        val side = s.world.side
        if (reached.size != side * side) {
            reached = IntArray(side * side)
            queue = IntArray(side * side)
            search = 0
        }
        search++
        reached[from] = search
        queue[0] = from
        var next = 0
        var met = 1
        while (next < met) {
            forTilesNear(side, queue[next++], 1) { t ->
                if (reached[t] != search && !isInWater(s, t) && distance(side, from, t) <= SettlementRates.FURTHEST_SITE) {
                    reached[t] = search
                    queue[met++] = t
                }
            }
        }
    }

    private companion object {
        const val WATER_WORTH = 1_000_000f
    }
}
