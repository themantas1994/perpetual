package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.Trait

/**
 * TRADE, once a day for a settlement: with the nearest other one within three times the reach it swaps goods, gains trust, and
 * each side may learn something that can be seen. Nobody has to walk there.
 */
internal class TradeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !tally.isDone(s, town.id, a.index) && partner(s, slot, town) != null

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val other = partner(s, slot, town) ?: return
        tally.setDone(s, town.id, a.index)
        val rng = ctx.rng(Stream.BEHAVIOUR)
        var turn = rng.int(tally.members(s, other.id))
        var there = -1
        tally.forMembers(s, other.id) { if (turn-- == 0) there = it }
        parts.meet(s, slot, there)
        swap(s, town, other, LifeModeRates.SWAP_PER_E * e)
        // Trust never falls
        town.trust[other.id] = (town.trust[other.id] ?: 0f) + LifeModeRates.TRADE_TRUST
        other.trust[town.id] = (other.trust[town.id] ?: 0f) + LifeModeRates.TRADE_TRUST
        watch(s, slot, other, ctx)
        watch(s, there, town, ctx)
    }

    private fun partner(s: SimState, slot: Int, town: Settlement): Settlement? {
        val reach = parts.reachOf(s, slot) * LifeModeRates.TRADE_REACH
        var best: Settlement? = null
        var nearest = reach + 1
        for (other in s.settlements) {
            val away = tilesBetween(s.world.side, town.home, other.home)
            if (other.id != town.id && away < nearest && tally.members(s, other.id) > 0) {
                best = other
                nearest = away
            }
        }
        return best
    }

    // ---- Goods

    /** Each side gives as much of one good as of the other, at most [most]. */
    private fun swap(s: SimState, a: Settlement, b: Settlement, most: Float) {
        val inA = tally.members(s, a.id)
        val inB = tally.members(s, b.id)
        val fed = !lacksFood(a, inA) && !lacksFood(b, inB)
        val fromA = gift(a, inA, b, inB, fed)
        val fromB = gift(b, inB, a, inA, fed)
        if (fromA < 0 || fromB < 0) return
        val units = minOf(
            most,
            minOf(a.stock[fromA], b.stock[fromB]),
            // No more than what evens them out, or it would come back tomorrow
            minOf(spare(a, inA, b, inB, fromA), spare(b, inB, a, inA, fromB)),
        )
        if (units < LifeModeRates.LEAST_SWAP) return
        a.stock[fromA] -= units
        b.stock[fromA] += units
        b.stock[fromB] -= units
        a.stock[fromB] += units
    }

    private fun lacksFood(town: Settlement, members: Int): Boolean = town.stock[Good.FOOD.ordinal] < members * LifeModeRates.LACKS_FOOD_DAYS

    /** How many days a good lasts them, by what a settlement wants of it. */
    private fun days(town: Settlement, members: Int, good: Int): Float = town.stock[good] / (members * LifeModeRates.WANTED[good])

    private fun spare(from: Settlement, inFrom: Int, to: Settlement, inTo: Int, good: Int): Float {
        val gap = days(from, inFrom, good) - days(to, inTo, good)
        return gap / (1 / (inFrom * LifeModeRates.WANTED[good]) + 1 / (inTo * LifeModeRates.WANTED[good]))
    }

    /**
     * The good that [from] has the most days of over [to], which lacks it most. When [minerals] come first, the best of those, if
     * there is one. -1 for none.
     */
    private fun gift(from: Settlement, inFrom: Int, to: Settlement, inTo: Int, minerals: Boolean): Int {
        var best = -1
        var most = 0f
        var ore = false
        for (good in 0 until Good.entries.size) {
            if (from.stock[good] < LifeModeRates.LEAST_SWAP || spare(from, inFrom, to, inTo, good) < LifeModeRates.LEAST_SWAP) continue
            val isOre = minerals && good in Good.COPPER.ordinal..Good.URANIUM.ordinal
            val gap = days(from, inFrom, good) - days(to, inTo, good)
            if ((isOre && !ore) || (isOre == ore && gap > most)) {
                best = good
                most = gap
                ore = isOre
            }
        }
        return best
    }

    // ---- Learning

    /** One try to learn, by watching, something that can be seen and that those of [from] know. */
    private fun watch(s: SimState, slot: Int, from: Settlement, ctx: SimContext) {
        val known = LongArray(KNOWN_WORDS)
        tally.forMembers(s, from.id) { member ->
            for (w in 0 until KNOWN_WORDS) known[w] = known[w] or s.humans.known[member * KNOWN_WORDS + w]
        }
        val open = s.tree.nodes.filter { node ->
            node.visible && known[node.index / Long.SIZE_BITS] and (1L shl (node.index % Long.SIZE_BITS)) != 0L &&
                !knows(s, slot, node.index) && isReady(s, slot, node)
        }
        if (open.isEmpty()) return
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val node = open[rng.int(open.size)].index
        var practise = 0
        tally.forMembers(s, from.id) { if (knows(s, it, node)) practise++ }
        val memory = s.humans.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal]
        // The more of them do it, up to twice as likely
        val share = 1 + practise / tally.members(s, from.id).toFloat()
        val chance = LifeModeRates.IMITATION * (LifeModeRates.IMITATION_MEMORY + memory) * share
        if (rng.chance(chance)) parts.learn(s, slot, node, ctx)
    }

    private fun isReady(s: SimState, slot: Int, node: TechNode): Boolean =
        node.knowledge.all { knows(s, slot, it) } && node.knowledgeAny.all { choice -> choice.any { knows(s, slot, it) } }
}
