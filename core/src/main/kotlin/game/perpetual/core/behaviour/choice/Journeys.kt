package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.humans.mindAt
import game.perpetual.core.world.poisonAt

/** Where people go when they travel for its own sake (spec 4.5, 4.15, 7.4). */
internal class Journeys(private val parts: OtherParts, private val walker: Walker) {
    /** Where to travel: the old home of a dream, a place of good memories, or somewhere new. -1 if they find nothing. */
    fun destination(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng): TileIndex {
        val dream = oldHome(s, slot)
        if (dream >= 0) return dream
        val here = s.humans.tile[slot]
        val range = travelRange(s, slot, ctx)
        val memories = mindAt(s, slot)?.memories
        if (memories != null && memories.isNotEmpty()) {
            val tile = memories[rng.int(memories.size)].tile
            val fits = tile >= 0 && tile != here && distance(s.world.side, here, tile) <= range
            if (fits && parts.feelingAt(s, s.humans.id[slot], tile) > BehaviourRates.GOOD_PLACE) return tile
        }
        val starving = day.groupOf[slot].let { it >= 0 && day.hungerOf(it) > BehaviourRates.STARVING }
        val side = s.world.side
        var spare = -1
        repeat(BehaviourRates.JOURNEY_TRIES) {
            val x = here % side + rng.int(2 * range + 1) - range
            val y = here / side + rng.int(2 * range + 1) - range
            val tile = y * side + x
            if (x !in 0 until side || y !in 0 until side || tile == here || s.world.water[tile].toInt() != 0) return@repeat
            if (poisonAt(s, tile) > s.humans.tolerance[slot * TOLERANCES + Tol.POISON_MAX.ordinal] ||
                isBadPlace(s, slot, tile)
            ) {
                return@repeat
            }
            // Whoever leaves a starving home looks for food
            if (!starving || ctx.resources.distance(ResourceTag.EDIBLE, tile) <= BehaviourRates.FORAGE_RANGE) return tile
            spare = tile
        }
        return spare
    }

    private fun travelRange(s: SimState, slot: Int, ctx: SimContext): Int {
        val endurance = BehaviourRates.TRAIT_BASE + BehaviourRates.TRAIT_GAIN * traitOf(s, slot, Trait.ENDURANCE)
        val map = if (walker.hasMap(s, slot)) BehaviourRates.MAP_RANGE_GAIN else 1f
        val tiles = BehaviourRates.JOURNEY_DAYS * walker.dailyTiles(s, slot, ctx) * endurance * map
        return tiles.toInt().coerceIn(1, s.world.side)
    }

    /** The old home a Perpetual dreams of, if it is within 40 tiles and they are not there (spec 7.4), else -1. */
    fun oldHome(s: SimState, slot: Int): TileIndex {
        val h = s.humans
        if (h.soul[slot] < 0 || ageDays(s, slot) < BehaviourRates.DREAM_AGE * Limits.DAYS_PER_YEAR) return -1
        val home = parts.dreamHome(s, h.id[slot])
        val away = if (home < 0) 0 else distance(s.world.side, h.tile[slot], home)
        return if (away in 1..BehaviourRates.DREAM_RANGE) home else -1
    }

    /**
     * Whether their memories of a place keep them away from it (spec 4.15). Nobody avoids their own home, and whoever is driven by
     * hunger or thirst avoids no place at all.
     */
    fun isBadPlace(s: SimState, slot: Int, tile: TileIndex): Boolean {
        if (needOf(s, slot, Need.HUNGER) >= BehaviourRates.PRESSING) return false
        if (needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST) return false
        // Their own home is where most go, and to look through a hundred memories takes longest
        return s.settlement(s.humans.settlement[slot])?.home != tile &&
            parts.feelingAt(s, s.humans.id[slot], tile) < BehaviourRates.BAD_PLACE
    }

    private companion object {
        const val TOLERANCES = 5
    }
}
