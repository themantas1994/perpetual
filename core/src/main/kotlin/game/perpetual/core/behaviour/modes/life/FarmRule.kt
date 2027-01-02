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
    private val fields = Fields(tally)

    // By settlement and range: the nearest tile found today for each kind of work
    private val wild = Kept(tally, Tally.RANGE_SLOTS)
    private val tired = Kept(tally, Tally.RANGE_SLOTS)
    private val workable = Kept(tally, Tally.RANGE_SLOTS)
    private val ground = tally.places.register(Kept(tally, Tally.RANGE_SLOTS))

    /** How many fields there were when none was found to work. */
    private val counted = Kept(tally, Tally.RANGE_SLOTS)

    private val order = LongArray((2 * LifeModeRates.FETCH_RANGE + 1) * (2 * LifeModeRates.FETCH_RANGE + 1))

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val range = range(s, slot)
        val r = tally.rangeSlot(range)
        val side = s.world.side
        return when (variant(a)) {
            Variant.GATHER -> wild.find(g, r, { isWildFood(s, it) }) {
                nearestTile(side, town.home, range) { isWildFood(s, it) }
            }

            Variant.FERTILISE -> tired.find(g, r, { isTired(s, it) }) {
                nearestTile(side, town.home, range) { isTired(s, it) }
            }

            else -> fieldToWork(s, slot, g, town, range, r)
        }
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        when (variant(a)) {
            Variant.GATHER -> gather(s, slot, town, e)
            Variant.FERTILISE -> fertilise(s, slot, g, town, e)
            else -> farm(s, slot, g, town, e)
        }
    }

    override fun foodOf(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        val kind = variant(a)
        val t = find(s, slot, g, town, a, ctx)
        if (kind == Variant.GATHER) return if (t < 0) 0f else takeable(s, t, LifeModeRates.SEEDS_PER_E * e)
        val count = (LifeModeRates.FIELDS_PER_E * e).toInt()
        if (t < 0 || count == 0) return 0f
        val full = LifeModeRates.YIELD_PER_GROWTH * growth(s, town, t) *
            (LifeModeRates.YIELD_BASE + LifeModeRates.YIELD_PER_LEVEL * levelOf(e))
        return count * when {
            kind == Variant.FERTILISE -> if (later) full * LifeModeRates.FERTILISE / 100f else 0f

            isSite(s, t, SiteType.FIELD) && inWindow(s, t) ->
                full * minOf(1f, s.world.tended[t] / LifeModeRates.FULL_TENDING.toFloat())

            else -> if (later) full / LifeModeRates.FULL_TENDING else 0f
        }
    }

    // ---- Fields

    /** A field to harvest or to tend, or the ground where the next one goes. */
    private fun fieldToWork(s: SimState, slot: Int, g: Int, town: Settlement, range: Int, r: Int): TileIndex {
        val field = workable.find(g, r, { isWorkable(s, it) }) {
            var count = 0
            val found = nearestTile(s.world.side, town.home, range) {
                if (isSite(s, it, SiteType.FIELD)) count++
                isWorkable(s, it)
            }
            // With none to work, all of them were counted
            counted.put(g, r, count)
            found
        }
        if (field >= 0) return field
        val room = knows(s, slot, tally.tree.sow) && counted.get(g, r) < wanted(s, g)
        return if (room) groundFor(s, g, town, range, r) else -1
    }

    private fun isWorkable(s: SimState, t: TileIndex): Boolean = isSite(s, t, SiteType.FIELD) &&
        if (inWindow(s, t)) isRipe(s, t) else s.world.tended[t] < LifeModeRates.FULL_TENDING

    private fun farm(s: SimState, slot: Int, g: Int, town: Settlement, e: Float) {
        val range = range(s, slot)
        var left = (LifeModeRates.FIELDS_PER_E * e).toInt()
        // The fields with the most work behind them come first, so that some are worked enough to be worth the harvest
        val list = fields.of(s, g, range) { inWindow(s, it) }
        if (fields.inWindow(list) > 0) {
            var i = 0
            while (left > 0 && i < fields.size(list)) {
                val t = fields.at(list, i)
                if (!isRipe(s, t)) break
                if (inWindow(s, t)) {
                    harvest(s, town, t)
                    fields.harvested(s, t)
                    noteTired(s, t)
                    parts.handle(s, slot, t)
                    left--
                } else {
                    i++
                }
            }
        }
        if (fields.size(list) > fields.inWindow(list)) {
            var i = fields.firstBelow(s, list, LifeModeRates.FULL_TENDING)
            while (left > 0 && i < fields.size(list)) {
                val t = fields.at(list, i)
                if (!inWindow(s, t)) {
                    tend(s, t, e)
                    fields.tended(s, t)
                    parts.handle(s, slot, t)
                    left--
                }
                i++
            }
        }
        if (!knows(s, slot, tally.tree.sow)) return
        var more = wanted(s, g) - fields.size(list)
        while (left > 0 && more > 0) {
            val t = groundFor(s, g, town, range, tally.rangeSlot(range))
            if (t < 0) return
            makeSite(s, t, SiteType.FIELD, levelOf(e))
            tend(s, t, e)
            fields.added(s, t)
            note(s, workable, t)
            noteTired(s, t)
            parts.handle(s, slot, t)
            left--
            more--
        }
    }

    /** The field [t] is new to the answers in [kept]: it is the answer where it is nearer than what was found. */
    private fun note(s: SimState, kept: Kept, t: TileIndex) {
        val side = s.world.side
        for (g in 0 until s.settlements.size) {
            val home = s.settlements[g].home
            val away = tilesBetween(side, home, t)
            for (r in 0 until tally.rangeCount) {
                if (away > tally.rangeAt(r)) continue
                val found = kept.get(g, r)
                if (found == UNKNOWN) continue
                val before = if (found < 0) Int.MAX_VALUE else tilesBetween(side, home, found)
                if (away < before || (away == before && t < found)) kept.put(g, r, t)
            }
        }
    }

    private fun noteTired(s: SimState, t: TileIndex) {
        if (isTired(s, t)) note(s, tired, t)
    }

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
    private fun wanted(s: SimState, g: Int): Int =
        StrictMath.ceil((tally.members(s, g) * LifeModeRates.FIELDS_PER_MEMBER).toDouble()).toInt()

    /** The nearest soil with nothing on it that is not in its harvest, a little way from home. -1 for none. */
    private fun groundFor(s: SimState, g: Int, town: Settlement, range: Int, r: Int): TileIndex =
        // Whether it is soil and out of its harvest stays so for the day: what makes new soil has the ground looked at again
        ground.find(g, r, { isFree(s, tally, it) }) {
            nearestTile(s.world.side, town.home, range, LifeModeRates.FIELD_FROM) { isGround(s, it) }
        }

    private fun isGround(s: SimState, t: TileIndex): Boolean = isFree(s, tally, t) && isSoil(s, t) && !inWindow(s, t)

    // ---- Wild plants and tired soil

    /** What is left standing does not count: [pick] never takes it. */
    private fun isWildFood(s: SimState, t: TileIndex): Boolean =
        isLand(s, t) && unitsOn(s, t, tally.plants.edible(s)) * LifeModeRates.BIOMASS_PER_UNIT >= SEEN_BIOMASS

    /** What [gather] would get from [at], at most [most]. */
    private fun takeable(s: SimState, at: TileIndex, most: Float): Float {
        var left = most
        val plants = tally.plants.edible(s)
        forTiles(s.world.side, at, LifeModeRates.GATHER_RANGE) { t ->
            if (left > 0f && isLand(s, t)) left -= unitsOn(s, t, plants)
        }
        return most - maxOf(0f, left)
    }

    private fun isTired(s: SimState, t: TileIndex): Boolean = isSite(s, t, SiteType.FIELD) && s.world.fatigue[t] >= LifeModeRates.FERTILISE

    private fun gather(s: SimState, slot: Int, town: Settlement, e: Float) {
        var left = LifeModeRates.SEEDS_PER_E * e
        val here = s.humans.tile[slot]
        val plants = tally.plants.edible(s)
        forTiles(s.world.side, here, LifeModeRates.GATHER_RANGE) { t ->
            if (left > 0f && isLand(s, t)) left -= pick(s, t, left, plants)
        }
        town.stock[Good.FOOD.ordinal] += LifeModeRates.SEEDS_PER_E * e - maxOf(0f, left)
    }

    private fun fertilise(s: SimState, slot: Int, g: Int, town: Settlement, e: Float) {
        val list = fields.of(s, g, range(s, slot)) { inWindow(s, it) }
        var count = 0
        for (i in 0 until fields.size(list)) {
            val t = fields.at(list, i)
            val fatigue = s.world.fatigue[t].toInt()
            if (fatigue <= 0) continue
            val away = tilesBetween(s.world.side, town.home, t).toLong()
            order[count++] = ((Byte.MAX_VALUE - fatigue).toLong() shl SCORE_BITS) or (away shl Int.SIZE_BITS) or t.toLong()
        }
        sortLongs(order, count)
        for (i in 0 until minOf(count, (LifeModeRates.FIELDS_PER_E * e).toInt())) {
            val t = order[i].toInt()
            s.world.fatigue[t] = maxOf(0, s.world.fatigue[t] - LifeModeRates.FERTILISE).toByte()
        }
    }

    private companion object {
        /** Where the score of a ranked tile begins in its key, above the distance and the tile. */
        const val SCORE_BITS = 40

        /** Biomass to be had from which plants count as there (spec 2.13). */
        const val SEEN_BIOMASS = 20
    }
}

/** What the ground needs to be `soil` (spec 2.13). */
private const val SOIL_FERTILITY = 4f
private const val SOIL_POISON = 5f

internal fun isSoil(s: SimState, t: TileIndex): Boolean =
    s.world.materials[s.world.material[t].toInt() and 0xFF].fertility >= SOIL_FERTILITY && poisonAt(s, t) <= SOIL_POISON
