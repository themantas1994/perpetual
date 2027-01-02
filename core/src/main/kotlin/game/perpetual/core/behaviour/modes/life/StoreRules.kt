package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** PREPARE: food that goes further, and that does less harm if it was cooked or pasteurised. */
internal class PrepareRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !covers(s, g, town, Aid.MEALS) || (isSafe(a) && !covers(s, g, town, Aid.SAFE_MEALS))

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val people = LifeModeRates.MEALS_PER_E * e
        town.raise(Aid.MEALS, people)
        town.raise(Aid.MEAL_GAIN, if (variant(a) == Variant.COOK) LifeModeRates.COOKED_GAIN else LifeModeRates.MEAL_GAIN)
        if (isSafe(a)) town.raise(Aid.SAFE_MEALS, people)
    }

    /** What the meals of the settlement gain by this day more than by what was prepared already. An empty store holds nothing to prepare. */
    override fun foodOf(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        val eaters = minOf(tally.members(s, g).toFloat(), town.stock[Good.FOOD.ordinal])
        val people = town.aidToday[Aid.MEALS.ordinal]
        val gain = town.aidToday[Aid.MEAL_GAIN.ordinal]
        val best = maxOf(gain, if (variant(a) == Variant.COOK) LifeModeRates.COOKED_GAIN else LifeModeRates.MEAL_GAIN)
        return best * minOf(eaters, people + LifeModeRates.MEALS_PER_E * e) - gain * minOf(eaters, people)
    }

    private fun isSafe(a: ActionDef): Boolean = variant(a) == Variant.COOK || variant(a) == Variant.PASTEURISE
}

/** PRESERVE: part of the stored food spoils more slowly. The first `storeFood` puts up a store, where the work goes further. */
internal class PreserveRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.stock[FOOD] - town.keptFood >= 1f

    /** What does not spoil in the days that food would otherwise last. */
    override fun foodOf(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        if (!later) return 0f
        val more = minOf(LifeModeRates.PRESERVED_PER_E * e, town.stock[FOOD] - minOf(town.keptFood, town.stock[FOOD]))
        return more * (1 - 1 / (1 + e))
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val stored = tally.places.has(s, g, SiteType.STORE)
        val effect = if (stored) e * LifeModeRates.SITE_BONUS else e
        val kept = minOf(town.keptFood, town.stock[FOOD])
        val more = minOf(LifeModeRates.PRESERVED_PER_E * effect, town.stock[FOOD] - kept)
        if (more > 0f) {
            val rate = LifeModeRates.SPOILAGE / (1 + effect)
            town.keptRate = (kept * town.keptRate + more * rate) / (kept + more)
            town.keptFood = kept + more
        }
        if (!stored && variant(a) == Variant.STORE_FOOD) {
            val t = tally.places.free(s, g)
            if (t >= 0) {
                makeSite(s, t, SiteType.STORE, levelOf(e))
                tally.places.made(s, SiteType.STORE)
            }
        }
    }

    private companion object {
        val FOOD = Good.FOOD.ordinal
    }
}

/**
 * CARRY: `carryWater` brings water to those who live far from it. The other actions bring home whatever is most wanted of what
 * lies on the land within reach: food, wood, fibre, stone, clay or sand. Minerals have to be dug (EXTRACT). What a day's walk does
 * not reach, ships and rail fetch: whoever brings it works at home.
 */
internal class CarryRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    private val far = FarSupply(tally)

    // By settlement, good and reach: the tile to fetch from, and how far the tiles around home are used up
    private val sources = Kept(tally, LOOSE.size * Tally.RANGE_SLOTS)
    private val used = Kept(tally, LOOSE.size * Tally.RANGE_SLOTS)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (variant(a) == Variant.CARRY_WATER) return if (isFarFromWater(s, slot, g, town, a, ctx)) town.home else -1
        val reach = parts.reachOf(s, slot)
        val good = mostWanted(s, g, town, reach)
        if (good < 0) return -1
        val t = source(s, g, town, reach, good)
        return if (isFar(s, town, t)) town.home else t
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (variant(a) == Variant.CARRY_WATER) {
            town.raise(Aid.WATER_CARRIED, LifeModeRates.WATER_PEOPLE_PER_E * e)
            town.raise(Aid.WATER_RANGE, waterRange(e))
            return
        }
        val reach = parts.reachOf(s, slot)
        val good = mostWanted(s, g, town, reach)
        if (good < 0) return
        val wanted = LOOSE[good]
        val from = source(s, g, town, reach, good)
        val load = LifeModeRates.CARRIED_PER_E * e
        var left = load
        var first = -1
        if (isFar(s, town, from)) {
            left -= take(s, from, wanted, left)
            if (left < load) first = from
            forTiles(s.world.side, from, LifeModeRates.FAR_AROUND) { t ->
                if (t != from && left > 0f && isLand(s, t)) {
                    val taken = take(s, t, wanted, left)
                    if (taken > 0f && first < 0) first = t
                    left -= taken
                }
            }
        } else {
            val side = s.world.side
            val near = minOf(reach, LifeModeRates.FETCH_RANGE)
            val x = maxOf(0, town.home % side - near)
            val y = maxOf(0, town.home / side - near)
            val width = minOf(side - 1, town.home % side + near) - x + 1
            val count = width * (minOf(side - 1, town.home / side + near) - y + 1)
            val key = good * Tally.RANGE_SLOTS + tally.rangeSlot(reach)
            var i = maxOf(0, used.get(g, key))
            // Tiles from the first on that hold nothing are passed over for the rest of the day
            var bare = i
            while (left > 0f && i < count) {
                val t = (y + i / width) * side + x + i % width
                if (isLand(s, t)) {
                    val taken = take(s, t, wanted, left)
                    if (taken > 0f && first < 0) first = t
                    left -= taken
                }
                if (bare == i && !(isLand(s, t) && holdsAny(s, t, wanted))) bare++
                i++
            }
            used.put(g, key, bare)
        }
        town.stock[wanted.ordinal] += load - maxOf(0f, left)
        if (first >= 0) parts.handle(s, slot, first)
    }

    override fun foodOf(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        if (variant(a) == Variant.CARRY_WATER) return 0f
        val good = mostWanted(s, g, town, parts.reachOf(s, slot))
        return if (good >= 0 && LOOSE[good] == Good.FOOD) LifeModeRates.CARRIED_PER_E * e else 0f
    }

    /** Whether water has to be carried, and can be from where it is. */
    private fun isFarFromWater(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (covers(s, g, town, Aid.WATER_CARRIED)) return false
        val away = ctx.resources.distance(ResourceTag.FRESH_WATER, town.home)
        return away > LifeModeRates.DRINK_RANGE && away <= waterRange(parts.effect(s, slot, a))
    }

    private fun waterRange(e: Float): Float = LifeModeRates.WATER_FAR_BASE + LifeModeRates.WATER_FAR_PER_E * e

    private fun isFar(s: SimState, town: Settlement, t: TileIndex): Boolean =
        tilesBetween(s.world.side, town.home, t) > LifeModeRates.FETCH_RANGE

    /**
     * The good within reach of which the settlement has the smallest part of what it wants, as its place in [LOOSE], -1 for none.
     */
    private fun mostWanted(s: SimState, g: Int, town: Settlement, reach: Int): Int {
        val members = tally.members(s, g)
        var best = -1
        var least = 1f
        for (i in LOOSE.indices) {
            val good = LOOSE[i].ordinal
            val share = town.stock[good] / (members * LifeModeRates.WANTED[good])
            if (share < least && source(s, g, town, reach, i) >= 0) {
                best = i
                least = share
            }
        }
        return best
    }

    /**
     * The nearest tile to home with the good on it, if a day's walk has none then one within the whole reach. -1 for none. It is
     * asked very often, so it is kept for the day.
     */
    private fun source(s: SimState, g: Int, town: Settlement, reach: Int, good: Int): TileIndex {
        val wanted = LOOSE[good]
        return sources.find(g, good * Tally.RANGE_SLOTS + tally.rangeSlot(reach), { isLand(s, it) && has(s, it, wanted) }) {
            val near = nearestTile(s.world.side, town.home, minOf(reach, LifeModeRates.FETCH_RANGE)) {
                isLand(s, it) && has(s, it, wanted)
            }
            if (near >= 0 || reach <= LifeModeRates.FETCH_RANGE) {
                near
            } else {
                far.find(s, town.home, reach, TAGS[good]) { isLand(s, it) && has(s, it, wanted) }
            }
        }
    }

    private fun plantsOf(s: SimState, good: Good): PlantLists.Species = when (good) {
        Good.FOOD -> tally.plants.edible(s)
        Good.WOOD -> tally.plants.woody(s)
        else -> tally.plants.fibrous(s)
    }

    private fun has(s: SimState, t: TileIndex, good: Good): Boolean = when (good) {
        Good.FOOD -> carrion(s, t) > 0 || unitsOn(s, t, plantsOf(s, good)) >= 1f
        Good.WOOD, Good.FIBRE -> unitsOn(s, t, plantsOf(s, good)) >= 1f
        else -> isGroundOf(s, t, good)
    }

    /** Whether there is anything at all of the good to take from the tile. */
    private fun holdsAny(s: SimState, t: TileIndex, good: Good): Boolean = when (good) {
        Good.FOOD -> carrion(s, t) > 0 || unitsOn(s, t, plantsOf(s, good)) > 0f
        Good.WOOD, Good.FIBRE -> unitsOn(s, t, plantsOf(s, good)) > 0f
        else -> isGroundOf(s, t, good)
    }

    /** Takes up to [most] of [good] from a tile and returns how much. Loose stone, clay and sand do not run out. */
    private fun take(s: SimState, t: TileIndex, good: Good, most: Float): Float = when (good) {
        Good.FOOD -> {
            val dead = minOf(carrion(s, t), most.toInt())
            s.world.carrion[t] = (carrion(s, t) - dead).toByte()
            dead + pick(s, t, most - dead, plantsOf(s, good))
        }

        Good.WOOD, Good.FIBRE -> pick(s, t, most, plantsOf(s, good))

        else -> if (isGroundOf(s, t, good)) most else 0f
    }

    private fun carrion(s: SimState, t: TileIndex): Int = s.world.carrion[t].toInt() and 0xFF

    /** Whether the ground here is loose [good], as the tags of spec 2.13 have it. */
    private fun isGroundOf(s: SimState, t: TileIndex, good: Good): Boolean {
        val material = s.world.materials[s.world.material[t].toInt() and 0xFF]
        return when (good) {
            Good.STONE -> material.hardness >= 5f

            Good.CLAY ->
                material.hardness >= 2f && material.hardness <= 3f && material.fertility >= 3f && material.fertility <= 6f &&
                    nearestTile(s.world.side, t, 1) { !isLand(s, it) } >= 0

            Good.SAND -> material.hardness <= 2f && material.fertility <= 2f

            else -> false
        }
    }

    private companion object {
        val LOOSE = arrayOf(Good.FOOD, Good.WOOD, Good.STONE, Good.FIBRE, Good.CLAY, Good.SAND)

        /** The tag that the supply of the map has for each of [LOOSE]. */
        val TAGS = arrayOf(
            ResourceTag.EDIBLE,
            ResourceTag.WOOD,
            ResourceTag.STONE,
            ResourceTag.FIBRE,
            ResourceTag.CLAY,
            ResourceTag.SAND,
        )
    }
}

/**
 * TRACK: the hunting of the settlement goes better for a day. One in 20 of its people, at least one, tracks for it on a day, and no
 * more than until the bonus is 1.
 */
internal class TrackRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    private val trackers = DayCount(tally)

    /** By settlement and range, the game that was found: the lowest ids first, so that the next is at hand when one is caught. */
    private val game = Kept(tally, Tally.RANGE_SLOTS * GAME_KEPT)
    private val lowest = IntArray(GAME_KEPT)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (town.aidToday[Aid.TRACKING.ordinal] >= LifeModeRates.MOST_TRACKING) return -1
        if (trackers.get(s, g) >= maxOf(1, tally.members(s, g) / LifeModeRates.PEOPLE_PER_TRACKER)) return -1
        val found = gameFor(s, g, town, range(s, slot))
        if (found < 0) return -1
        val t = s.animals.tile[s.animals.slotOf(found)]
        return if (isLand(s, t)) t else town.home
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.TRACKING, LifeModeRates.TRACKING_PER_E * e)
        trackers.set(s, g, trackers.get(s, g) + 1)
    }

    /** The wild land animal of the lowest id within [range] of home, -1 for none. */
    private fun gameFor(s: SimState, g: Int, town: Settlement, range: Int): Int {
        val first = tally.rangeSlot(range) * GAME_KEPT
        for (k in 0 until GAME_KEPT) {
            val id = game.get(g, first + k)
            if (id == UNKNOWN) break
            // -1 says that there were no more
            if (id < 0) return -1
            if (tally.animals.isWild(s, id)) return id
        }
        tally.animals.lowestLand(s, town.home, range, lowest)
        for (k in 0 until GAME_KEPT) game.put(g, first + k, lowest[k])
        return lowest[0]
    }

    private companion object {
        const val GAME_KEPT = 8
    }
}
