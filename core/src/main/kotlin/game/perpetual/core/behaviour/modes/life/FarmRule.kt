package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.growthFactor
import game.perpetual.core.world.poisonAt

/**
 * FARM. Fields near home are tended through the year and harvested in the 30 days of their half of the world. `gatherSeed` takes
 * wild plants and `fertilise` rests tired soil. Every other action works the fields, and lays them out for whoever can sow.
 */
internal class FarmRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** Room to put the fields of one settlement in order, filled anew each time. */
    private val order = LongArray((2 * LifeModeRates.FETCH_RANGE + 1) * (2 * LifeModeRates.FETCH_RANGE + 1))

    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        place(s, slot, town, a, ctx) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val side = s.world.side
        val range = range(s, slot)
        return when (a.id) {
            GATHER -> nearestTile(side, town.home, range) { isLand(s, it) && edibleOn(s, it) >= SEEN_BIOMASS }

            FERTILISE -> nearestTile(side, town.home, range) {
                isSite(s, it, SiteType.FIELD) && s.world.fatigue[it] >= LifeModeRates.FERTILISE
            }

            else -> fieldToWork(s, slot, town, range)
        }
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        when (a.id) {
            GATHER -> gather(s, slot, town, e)
            FERTILISE -> fertilise(s, slot, town, e)
            else -> farm(s, slot, town, e)
        }
    }

    // ---- Fields

    /** A field to harvest or to tend, or the ground where the next one goes. */
    private fun fieldToWork(s: SimState, slot: Int, town: Settlement, range: Int): TileIndex {
        var fields = 0
        val field = nearestTile(s.world.side, town.home, range) {
            val isField = isSite(s, it, SiteType.FIELD)
            if (isField) fields++
            isField && if (inWindow(s, it)) isRipe(s, it) else s.world.tended[it] < LifeModeRates.FULL_TENDING
        }
        if (field >= 0) return field
        // With none to work, all of them were counted
        return if (knowsAction(s, slot, SOW) && fields < wanted(s, town)) ground(s, town, range) else -1
    }

    private fun farm(s: SimState, slot: Int, town: Settlement, e: Float) {
        val range = range(s, slot)
        var left = (LifeModeRates.FIELDS_PER_E * e).toInt()
        // The fields with the most work behind them come first, so that some are worked enough to be worth the harvest
        val fields = rank(s, town.home, range) { if (isSite(s, it, SiteType.FIELD)) s.world.tended[it].toInt() else -1 }
        for (i in 0 until fields) {
            if (left == 0) return
            val t = ranked(i)
            if (!inWindow(s, t) || !isRipe(s, t)) continue
            harvest(s, town, t)
            parts.handle(s, slot, t)
            left--
        }
        for (i in 0 until fields) {
            if (left == 0) return
            val t = ranked(i)
            if (inWindow(s, t) || s.world.tended[t] >= LifeModeRates.FULL_TENDING) continue
            tend(s, t, e)
            parts.handle(s, slot, t)
            left--
        }
        if (!knowsAction(s, slot, SOW)) return
        var more = wanted(s, town) - fields
        while (left > 0 && more > 0) {
            val t = ground(s, town, range)
            if (t < 0) return
            makeSite(s, t, SiteType.FIELD, levelOf(e))
            tend(s, t, e)
            parts.handle(s, slot, t)
            left--
            more--
        }
    }

    /**
     * Puts in order the tiles within [range] of [centre] that have a [score] of 0 or more: the highest first, then the nearest,
     * then the first. Returns how many there are.
     */
    private inline fun rank(s: SimState, centre: TileIndex, range: Int, score: (TileIndex) -> Int): Int {
        var count = 0
        forTiles(s.world.side, centre, range) { t ->
            val points = score(t)
            if (points >= 0) {
                val first = (Short.MAX_VALUE - points).toLong()
                order[count++] = (first shl SCORE_BITS) or (tilesBetween(s.world.side, centre, t).toLong() shl Int.SIZE_BITS) or t.toLong()
            }
        }
        order.sort(0, count)
        return count
    }

    private fun ranked(i: Int): TileIndex = order[i].toInt()

    private fun tend(s: SimState, t: TileIndex, e: Float) {
        s.world.tended[t]++
        s.world.siteLevel[t] = levelOf(e).toByte()
    }

    private fun harvest(s: SimState, town: Settlement, t: TileIndex) {
        val world = s.world
        val tending = minOf(1f, world.tended[t] / LifeModeRates.FULL_TENDING.toFloat())
        val level = LifeModeRates.YIELD_BASE + LifeModeRates.YIELD_PER_LEVEL * world.siteLevel[t]
        val seasons = 1 + town.aid[Aid.SEASONS.ordinal]
        town.stock[Good.FOOD.ordinal] += LifeModeRates.YIELD_PER_GROWTH * growth(s, town, t) * level * tending * seasons
        world.fatigue[t] = minOf(100, world.fatigue[t] + LifeModeRates.HARVEST_TIRES).toByte()
        world.tended[t] = 0
    }

    /** In a drought the ground of the warned counts as halfway between what it holds and 50. */
    private fun growth(s: SimState, town: Settlement, t: TileIndex): Float {
        val world = s.world
        if (world.droughtDaysLeft <= 0 || town.aid[Aid.WARNING.ordinal] <= 0f) return growthFactor(s, t)
        val moisture = world.moisture[t]
        world.moisture[t] = ((moisture + LifeModeRates.WARNED_MOISTURE) / 2).toByte()
        val growth = growthFactor(s, t)
        world.moisture[t] = moisture
        return growth
    }

    private fun isRipe(s: SimState, t: TileIndex): Boolean = s.world.tended[t] >= LifeModeRates.HARVEST_FROM

    private fun inWindow(s: SimState, t: TileIndex): Boolean {
        val north = 2 * (t / s.world.side) < s.world.side
        val first = if (north) LifeModeRates.NORTH_WINDOW else LifeModeRates.SOUTH_WINDOW
        return s.tick % Limits.DAYS_PER_YEAR - first in 0 until LifeModeRates.WINDOW_DAYS
    }

    /** Fields that the settlement should have. */
    private fun wanted(s: SimState, town: Settlement): Int =
        StrictMath.ceil((tally.members(s, town.id) * LifeModeRates.FIELDS_PER_MEMBER).toDouble()).toInt()

    /** The nearest soil with nothing on it that is not in its harvest, a little way from home. -1 for none. */
    private fun ground(s: SimState, town: Settlement, range: Int): TileIndex =
        nearestTile(s.world.side, town.home, range, LifeModeRates.FIELD_FROM) { isFree(s, it) && isSoil(s, it) && !inWindow(s, it) }

    private fun isSoil(s: SimState, t: TileIndex): Boolean =
        s.world.materials[s.world.material[t].toInt() and 0xFF].fertility >= SOIL_FERTILITY && poisonAt(s, t) <= SOIL_POISON

    // ---- Wild plants and tired soil

    private fun edibleOn(s: SimState, t: TileIndex): Int = biomass(s, t) { s.plantSpecies[it].edible >= LifeModeRates.EDIBLE_PLANT }

    private fun gather(s: SimState, slot: Int, town: Settlement, e: Float) {
        var left = LifeModeRates.SEEDS_PER_E * e
        val here = s.humans.tile[slot]
        forTiles(s.world.side, here, LifeModeRates.GATHER_RANGE) { t ->
            if (left > 0f && isLand(s, t)) {
                left -= pick(s, t, left) { s.plantSpecies[it].edible >= LifeModeRates.EDIBLE_PLANT }
            }
        }
        town.stock[Good.FOOD.ordinal] += LifeModeRates.SEEDS_PER_E * e - maxOf(0f, left)
    }

    private fun fertilise(s: SimState, slot: Int, town: Settlement, e: Float) {
        val tired = rank(s, town.home, range(s, slot)) {
            if (isSite(s, it, SiteType.FIELD) && s.world.fatigue[it] > 0) s.world.fatigue[it].toInt() else -1
        }
        for (i in 0 until minOf(tired, (LifeModeRates.FIELDS_PER_E * e).toInt())) {
            val t = ranked(i)
            s.world.fatigue[t] = maxOf(0, s.world.fatigue[t] - LifeModeRates.FERTILISE).toByte()
        }
    }

    private companion object {
        const val GATHER = "gatherSeed"
        const val FERTILISE = "fertilise"
        const val SOW = "sowField"

        /** Where the score of a ranked tile begins in its key, above the distance and the tile. */
        const val SCORE_BITS = 40

        /** Biomass from which plants count as there (spec 2.13). */
        const val SEEN_BIOMASS = 20

        /** What the ground needs to be `soil` (spec 2.13). */
        const val SOIL_FERTILITY = 4f
        const val SOIL_POISON = 5f
    }
}
