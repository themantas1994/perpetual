package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** PREPARE: food that goes further, and that does less harm if it was cooked or pasteurised. */
internal class PrepareRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !covers(s, town, Aid.MEALS) || (isSafe(a) && !covers(s, town, Aid.SAFE_MEALS))

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val people = LifeModeRates.MEALS_PER_E * e
        town.raise(Aid.MEALS, people)
        town.raise(Aid.MEAL_GAIN, if (a.id == COOK) LifeModeRates.COOKED_GAIN else LifeModeRates.MEAL_GAIN)
        if (isSafe(a)) town.raise(Aid.SAFE_MEALS, people)
    }

    private fun isSafe(a: ActionDef): Boolean = a.id == COOK || a.id == "pasteurise"

    private companion object {
        const val COOK = "cook"
    }
}

/** PRESERVE: part of the stored food spoils more slowly. The first `storeFood` puts up a store, where the work goes further. */
internal class PreserveRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.stock[FOOD] - town.keptFood >= 1f

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val stored = hasSite(s, town.home, SiteType.STORE)
        val effect = if (stored) e * LifeModeRates.SITE_BONUS else e
        val kept = minOf(town.keptFood, town.stock[FOOD])
        val more = minOf(LifeModeRates.PRESERVED_PER_E * effect, town.stock[FOOD] - kept)
        if (more > 0f) {
            val rate = LifeModeRates.SPOILAGE / (1 + effect)
            town.keptRate = (kept * town.keptRate + more * rate) / (kept + more)
            town.keptFood = kept + more
        }
        if (!stored && a.id == "storeFood") {
            val t = nearestTile(s.world.side, town.home, LifeModeRates.TOWN_RANGE) { isFree(s, it) }
            if (t >= 0) makeSite(s, t, SiteType.STORE, levelOf(e))
        }
    }

    private companion object {
        val FOOD = Good.FOOD.ordinal
    }
}

/**
 * CARRY: `carryWater` brings water to those who live far from it. The other actions bring home whatever is most wanted of what
 * lies on the land within reach: food, wood, fibre, stone, clay or sand. Minerals have to be dug (EXTRACT).
 */
internal class CarryRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        if (a.id == WATER) isFarFromWater(s, slot, town, a, ctx) else place(s, slot, town, a, ctx) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (a.id == WATER) return town.home
        val good = mostWanted(s, slot, town)
        return if (good == null) -1 else source(s, town, range(s, slot), good)
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (a.id == WATER) {
            town.raise(Aid.WATER_CARRIED, LifeModeRates.WATER_PEOPLE_PER_E * e)
            town.raise(Aid.WATER_RANGE, waterRange(e))
            return
        }
        val good = mostWanted(s, slot, town) ?: return
        val load = LifeModeRates.CARRIED_PER_E * e
        var left = load
        var from = -1
        forTiles(s.world.side, town.home, range(s, slot)) { t ->
            if (left > 0f && isLand(s, t)) {
                val taken = take(s, t, good, left)
                if (taken > 0f && from < 0) from = t
                left -= taken
            }
        }
        town.stock[good.ordinal] += load - maxOf(0f, left)
        if (from >= 0) parts.handle(s, slot, from)
    }

    /** Whether water has to be carried, and can be from where it is. */
    private fun isFarFromWater(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (covers(s, town, Aid.WATER_CARRIED)) return false
        val away = ctx.resources.distance(game.perpetual.core.contracts.ResourceTag.FRESH_WATER, town.home)
        return away > LifeModeRates.DRINK_RANGE && away <= waterRange(parts.effect(s, slot, a))
    }

    private fun waterRange(e: Float): Float = LifeModeRates.WATER_FAR_BASE + LifeModeRates.WATER_FAR_PER_E * e

    /** The good on the land within reach of which the settlement has the smallest part of what it wants, null for none. */
    private fun mostWanted(s: SimState, slot: Int, town: Settlement): Good? {
        val members = tally.members(s, town.id)
        var best: Good? = null
        var least = 1f
        for (good in LOOSE) {
            val share = town.stock[good.ordinal] / (members * LifeModeRates.WANTED[good.ordinal])
            if (share < least && source(s, town, range(s, slot), good) >= 0) {
                best = good
                least = share
            }
        }
        return best
    }

    /** The nearest tile to home with [good] on it, -1 for none. It is asked very often, so it is kept for the day. */
    private fun source(s: SimState, town: Settlement, range: Int, good: Good): TileIndex = tally.nearest(
        s,
        town.id,
        good.ordinal * RANGES + range,
        holds = { isLand(s, it) && has(s, it, good) },
        look = { nearestTile(s.world.side, town.home, range) { isLand(s, it) && has(s, it, good) } },
    )

    private fun has(s: SimState, t: TileIndex, good: Good): Boolean = when (good) {
        Good.FOOD -> carrion(s, t) > 0 || unitsOn(s, t) { isPlantOf(s, it, good) } >= 1f
        Good.WOOD, Good.FIBRE -> unitsOn(s, t) { isPlantOf(s, it, good) } >= 1f
        else -> isGroundOf(s, t, good)
    }

    /** Takes up to [most] of [good] from a tile and returns how much. Loose stone, clay and sand do not run out. */
    private fun take(s: SimState, t: TileIndex, good: Good, most: Float): Float = when (good) {
        Good.FOOD -> {
            val dead = minOf(carrion(s, t), most.toInt())
            s.world.carrion[t] = (carrion(s, t) - dead).toByte()
            dead + pick(s, t, most - dead) { isPlantOf(s, it, good) }
        }

        Good.WOOD, Good.FIBRE -> pick(s, t, most) { isPlantOf(s, it, good) }

        else -> if (isGroundOf(s, t, good)) most else 0f
    }

    private fun carrion(s: SimState, t: TileIndex): Int = s.world.carrion[t].toInt() and 0xFF

    private fun isPlantOf(s: SimState, species: Int, good: Good): Boolean {
        val plant = s.plantSpecies[species]
        return when (good) {
            Good.FOOD -> plant.edible >= LifeModeRates.EDIBLE_PLANT
            Good.WOOD -> plant.woody >= LifeModeRates.TIMBER_PLANT
            else -> plant.fibre >= LifeModeRates.TIMBER_PLANT
        }
    }

    /** Whether the ground here is loose [good], as the tags of spec 2.13 have it. */
    private fun isGroundOf(s: SimState, t: TileIndex, good: Good): Boolean {
        val material = s.world.materials[s.world.material[t].toInt() and 0xFF]
        return when (good) {
            Good.STONE -> material.hardness >= 5f

            Good.CLAY ->
                material.hardness in 2f..3f && material.fertility in 3f..6f &&
                    nearestTile(s.world.side, t, 1) { !isLand(s, it) } >= 0

            Good.SAND -> material.hardness <= 2f && material.fertility <= 2f

            else -> false
        }
    }

    private companion object {
        const val WATER = "carryWater"

        /** More than any range, to make one number of a good and a range. */
        const val RANGES = 100
        val LOOSE = listOf(Good.FOOD, Good.WOOD, Good.STONE, Good.FIBRE, Good.CLAY, Good.SAND)
    }
}

/** TRACK: the hunting of the settlement goes better for a day. */
internal class TrackRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.aidToday[Aid.TRACKING.ordinal] < LifeModeRates.MOST_TRACKING && game(s, slot, town) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val t = s.animals.tile[game(s, slot, town)]
        return if (isLand(s, t)) t else town.home
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.TRACKING, LifeModeRates.TRACKING_PER_E * e)
    }

    /** A wild land animal within reach of home, the lowest id of them. -1 for none. */
    private fun game(s: SimState, slot: Int, town: Settlement): Int {
        val animals = s.animals
        var best = -1
        tally.forAnimals(s, town.home, range(s, slot)) { at ->
            val habitat = s.animalSpecies[animals.species[at].toInt() and 0xFF].habitat
            if (animals.owner[at] < 0 && habitat != Habitat.WATER && (best < 0 || animals.id[at] < animals.id[best])) best = at
        }
        return best
    }
}
