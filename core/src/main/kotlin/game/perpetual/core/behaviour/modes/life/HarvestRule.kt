package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/** HARVEST_ANIMAL: a wild animal within a day's walk, or a fish in water within 3 tiles, is food and hide for the store. */
internal class HarvestRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        place(s, slot, town, a, ctx) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val here = s.humans.tile[slot]
        if (a.id != FISH) {
            val prey = preyNear(s, here, LifeModeRates.HUNT_RANGE, fish = false)
            return when {
                prey < 0 -> -1
                isLand(s, s.animals.tile[prey]) -> s.animals.tile[prey]
                else -> here
            }
        }
        if (preyNear(s, here, LifeModeRates.FISH_RANGE, fish = true) >= 0) return here
        // A shore that a day's walk leads to, from which the fish are within 3
        val fish = preyNear(s, here, LifeModeRates.FISH_RANGE + LifeModeRates.HUNT_RANGE, fish = true)
        if (fish < 0) return -1
        val side = s.world.side
        return nearestTile(side, here, LifeModeRates.HUNT_RANGE) {
            isLand(s, it) && tilesBetween(side, it, s.animals.tile[fish]) <= LifeModeRates.FISH_RANGE
        }
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val fish = a.id == FISH
        val range = if (fish) LifeModeRates.FISH_RANGE else LifeModeRates.HUNT_RANGE
        val prey = preyNear(s, s.humans.tile[slot], range, fish)
        if (prey < 0) return
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val animals = s.animals
        val kind = s.animalSpecies[animals.species[prey].toInt() and 0xFF]
        val temper = animals.temper[prey]
        val tracked = 1 + town.aid[Aid.TRACKING.ordinal]
        val success = minOf(LifeModeRates.MOST_SUCCESS, LifeModeRates.SUCCESS_PER_E * e * tracked)
        if (rng.chance(success)) {
            val share = if (knowsAction(s, slot, BUTCHER)) 1f else LifeModeRates.UNBUTCHERED
            town.stock[Good.FOOD.ordinal] += kind.size * LifeModeRates.FOOD_PER_SIZE * share
            town.stock[Good.HIDE.ordinal] += kind.size * LifeModeRates.HIDE_PER_SIZE
            ctx.signs.raise(animals.tile[prey], Phenomenon.DEAD_ANIMAL.ordinal)
            animals.remove(prey)
        }
        if (rng.chance(LifeModeRates.INJURY_CHANCE * temper / LifeModeRates.INJURY_TEMPER)) injure(s, slot, kind.size, kind.name, ctx)
    }

    private fun injure(s: SimState, slot: Int, size: Float, beast: String, ctx: SimContext) {
        val h = s.humans
        val harm = minOf(LifeModeRates.WORST_INJURY, LifeModeRates.INJURY_PER_SIZE * size)
        h.hurt(slot, DeathCause.ACCIDENT, harm)
        h.wound[slot] = minOf(100f, h.wound[slot] + harm)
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

    /** The nearest wild animal of the water, or of the land, the lowest id of equals. -1 for none. */
    private fun preyNear(s: SimState, from: TileIndex, range: Int, fish: Boolean): Int {
        val animals = s.animals
        var best = -1
        var nearest = 0
        tally.forAnimals(s, from, range) { at ->
            val habitat = s.animalSpecies[animals.species[at].toInt() and 0xFF].habitat
            if (animals.owner[at] < 0 && (habitat == Habitat.WATER) == fish) {
                val away = tilesBetween(s.world.side, from, animals.tile[at])
                if (best < 0 || away < nearest || (away == nearest && animals.id[at] < animals.id[best])) {
                    best = at
                    nearest = away
                }
            }
        }
        return best
    }

    private companion object {
        const val FISH = "fish"
        const val BUTCHER = "butcher"
    }
}
