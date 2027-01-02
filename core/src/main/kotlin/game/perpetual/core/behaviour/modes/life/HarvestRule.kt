package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/** HARVEST_ANIMAL: a wild animal within a day's walk, or a fish in water within 3 tiles, is food and hide for the store. */
internal class HarvestRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val here = s.humans.tile[slot]
        val animals = tally.animals
        if (variant(a) != Variant.FISH) {
            val prey = animals.landPrey(s, here)
            if (prey < 0) return -1
            val t = s.animals.tile[prey]
            return if (isLand(s, t)) t else here
        }
        if (animals.fish(s, here, far = false) >= 0) return here
        // A shore that a day's walk leads to, from which the fish are within 3
        val fish = animals.fish(s, here, far = true)
        return if (fish < 0) -1 else animals.shore(s, here, fish)
    }

    override fun foodOf(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        val here = s.humans.tile[slot]
        val prey = if (variant(a) == Variant.FISH) {
            tally.animals.fish(s, here, far = false).let { if (it >= 0) it else tally.animals.fish(s, here, far = true) }
        } else {
            tally.animals.landPrey(s, here)
        }
        if (prey < 0) return 0f
        return success(town, e) * yieldOf(s, slot, s.animalSpecies[s.animals.species[prey].toInt() and 0xFF].size)
    }

    private fun success(town: Settlement, e: Float): Float =
        minOf(LifeModeRates.MOST_SUCCESS, LifeModeRates.SUCCESS_PER_E * e * (1 + town.aid[Aid.TRACKING.ordinal]))

    /** The food of a catch of this [size]. */
    private fun yieldOf(s: SimState, slot: Int, size: Float): Float =
        size * LifeModeRates.FOOD_PER_SIZE * if (knows(s, slot, tally.tree.butcher)) 1f else LifeModeRates.UNBUTCHERED

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val here = s.humans.tile[slot]
        val prey = if (variant(a) == Variant.FISH) tally.animals.fish(s, here, far = false) else tally.animals.landPrey(s, here)
        if (prey < 0) return
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val animals = s.animals
        val kind = s.animalSpecies[animals.species[prey].toInt() and 0xFF]
        val temper = animals.temper[prey]
        if (rng.chance(success(town, e))) {
            town.stock[Good.FOOD.ordinal] += yieldOf(s, slot, kind.size)
            town.stock[Good.HIDE.ordinal] += kind.size * LifeModeRates.HIDE_PER_SIZE
            ctx.signs.raise(animals.tile[prey], Phenomenon.DEAD_ANIMAL.ordinal)
            animals.remove(prey)
        }
        if (rng.chance(LifeModeRates.INJURY_CHANCE * temper / LifeModeRates.INJURY_TEMPER)) injure(s, slot, g, kind.size, kind.name, ctx)
    }

    private fun injure(s: SimState, slot: Int, g: Int, size: Float, beast: String, ctx: SimContext) {
        val h = s.humans
        val harm = minOf(LifeModeRates.WORST_INJURY, LifeModeRates.INJURY_PER_SIZE * size)
        h.hurt(slot, DeathCause.ACCIDENT, harm)
        h.wound[slot] = minOf(100f, h.wound[slot] + harm)
        if (h.health[slot] <= 0f) tally.gone(g)
        ctx.events += SimEvent(
            s.tick,
            EventKind.INJURY,
            actor = h.id[slot],
            tile = h.tile[slot],
            tag = DeathCause.ACCIDENT.name,
            actorName = h.name[slot],
            otherName = beast,
        )
    }
}
