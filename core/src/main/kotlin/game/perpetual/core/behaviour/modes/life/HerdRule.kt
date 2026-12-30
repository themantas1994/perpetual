package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** HERD: a herder keeps 15 x E of the settlement's animals, each once a day, and tames more while there are fewer. */
internal class HerdRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        place(s, slot, town, a, ctx) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val herd = tally.herd(s, town.id)
        if (herd.size > (tally.kept[town.id] ?: 0)) return town.home
        var wild = tamable(s, s.humans.tile[slot])
        if (wild < 0) wild = tamable(s, town.home)
        return when {
            wild < 0 -> -1
            isLand(s, s.animals.tile[wild]) -> s.animals.tile[wild]
            else -> town.home
        }
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val herd = tally.herd(s, town.id)
        val from = tally.kept[town.id] ?: 0
        val to = from + (LifeModeRates.ANIMALS_PER_E * e).toInt()
        var food = 0f
        for (i in from until minOf(to, herd.size)) {
            val at = s.animals.slotOf(herd[i])
            if (at >= 0 && s.animals.health[at] > 0f) {
                food += LifeModeRates.HERD_FOOD_PER_SIZE * s.animalSpecies[s.animals.species[at].toInt() and 0xFF].size
            }
        }
        town.stock[Good.FOOD.ordinal] += food
        tally.kept[town.id] = to
        if (to <= herd.size) return
        val wild = tamable(s, s.humans.tile[slot])
        if (wild < 0) return
        s.animals.owner[wild] = town.id
        herd += s.animals.id[wild]
    }

    /** The nearest wild land animal that is mild enough to tame, the lowest id of equals. -1 for none. */
    private fun tamable(s: SimState, from: TileIndex): Int {
        val animals = s.animals
        var best = -1
        var nearest = 0
        tally.forAnimals(s, from, LifeModeRates.TAME_RANGE) { at ->
            val habitat = s.animalSpecies[animals.species[at].toInt() and 0xFF].habitat
            if (animals.owner[at] < 0 && habitat != Habitat.WATER && animals.temper[at] <= LifeModeRates.TAMABLE_TEMPER) {
                val away = tilesBetween(s.world.side, from, animals.tile[at])
                if (best < 0 || away < nearest || (away == nearest && animals.id[at] < animals.id[best])) {
                    best = at
                    nearest = away
                }
            }
        }
        return best
    }
}
