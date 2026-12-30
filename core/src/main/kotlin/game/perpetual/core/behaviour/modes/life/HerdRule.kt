package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** HERD: a herder keeps 15 x E of the settlement's animals, each once a day, and tames more while there are fewer. */
internal class HerdRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** How many tame animals have been seen to today. */
    private val kept = DayCount(tally)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (tally.animals.herdSize(s, g) > kept.get(s, g)) return town.home
        var wild = tally.animals.tamable(s, s.humans.tile[slot])
        if (wild < 0) wild = tally.animals.tamable(s, town.home)
        if (wild < 0) return -1
        val t = s.animals.tile[wild]
        return if (isLand(s, t)) t else town.home
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val size = tally.animals.herdSize(s, g)
        val from = kept.get(s, g)
        val to = from + (LifeModeRates.ANIMALS_PER_E * e).toInt()
        var food = 0f
        for (i in from until minOf(to, size)) {
            val at = s.animals.slotOf(tally.animals.herdAt(g, i))
            if (at >= 0 && s.animals.health[at] > 0f) {
                food += LifeModeRates.HERD_FOOD_PER_SIZE * s.animalSpecies[s.animals.species[at].toInt() and 0xFF].size
            }
        }
        town.stock[Good.FOOD.ordinal] += food
        kept.set(s, g, to)
        if (to <= size) return
        val wild = tally.animals.tamable(s, s.humans.tile[slot])
        if (wild < 0) return
        s.animals.owner[wild] = town.id
        tally.animals.addToHerd(g, s.animals.id[wild])
    }
}
