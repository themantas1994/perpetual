package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait

/**
 * TRADE, once a day for a settlement: with the nearest other one within three times the reach, or within the links of either, it
 * swaps goods, gains trust, and each side may learn something that can be seen. Nobody has to walk there.
 */
internal class TradeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement and reach, the position of the one to trade with. */
    private val partners = Kept(tally, Tally.RANGE_SLOTS)

    /** By settlement, the nodes that any of its members knows, and the `Tally.stamp` under which they were put together. */
    private var knownThere = LongArray(0)
    private var knownAt = IntArray(0)

    private var open = IntArray(0)

    private var steps = arrayOfNulls<Any>(0)

    /** The id of each settlement, by position, as the object that the trust maps take. */
    private var boxed = arrayOfNulls<Int>(0)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        if (!tally.isDone(s, g, a.index) && partner(s, slot, g, town) >= 0) town.home else -1

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val found = partner(s, slot, g, town)
        if (found < 0) return
        val other = s.settlements[found]
        tally.setDone(s, g, a.index)
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val there = tally.slotAt(tally.startOf(s, found) + rng.int(tally.members(s, found)))
        parts.meet(s, slot, there)
        val ledger = 1 + minOf(LifeModeRates.MOST_LEDGER, town.aid[Aid.LEDGER.ordinal])
        swap(s, g, town, found, other, LifeModeRates.SWAP_PER_E * e * ledger)
        // Trust never falls
        trust(town, found, other.id)
        trust(other, g, town.id)
        watch(s, slot, g, found, ctx)
        watch(s, there, found, g, ctx)
    }

    /** Adds to the trust of [town] in the settlement [id], which stands at [g]. */
    @Suppress("UNCHECKED_CAST")
    private fun trust(town: Settlement, g: Int, id: Int) {
        if (g >= boxed.size) boxed = boxed.copyOf(maxOf(g + 1, boxed.size * 2))
        // Java makes a new object of an id past 127 each time it goes into a map, unless the same one is handed over again
        var key = boxed[g]
        if (key == null || key != id) {
            key = id
            boxed[g] = key
        }
        val trust = town.trust as MutableMap<Any, Any>
        val after = ((trust[key as Any] as Float?) ?: 0f) + LifeModeRates.TRADE_TRUST
        trust[key as Any] = boxedTrust(after)
    }

    /** The same for the values: trust from trade alone is a whole number of steps, and the first of these are made only once. */
    private fun boxedTrust(value: Float): Any {
        val step = (value / LifeModeRates.TRADE_TRUST).toInt()
        if (step >= KEPT_STEPS || step * LifeModeRates.TRADE_TRUST != value) return value
        if (step >= steps.size) steps = steps.copyOf(maxOf(step + 1, steps.size * 2))
        return steps[step] ?: (value as Any).also { steps[step] = it }
    }

    /** The position of the settlement to trade with, -1 for none. */
    private fun partner(s: SimState, slot: Int, g: Int, town: Settlement): Int {
        val reach = parts.reachOf(s, slot)
        return partners.find(g, tally.rangeSlot(reach), { true }) {
            val ours = maxOf((reach * LifeModeRates.TRADE_REACH).toFloat(), town.aid[Aid.LINK.ordinal])
            var best = -1
            var nearest = Int.MAX_VALUE
            for (i in 0 until s.settlements.size) {
                val other = s.settlements[i]
                val away = tilesBetween(s.world.side, town.home, other.home)
                if (i != g && away < nearest && away <= maxOf(ours, other.aid[Aid.LINK.ordinal]) && tally.members(s, i) > 0) {
                    best = i
                    nearest = away
                }
            }
            best
        }
    }

    // ---- Goods

    /** Each side gives as much of one good as of the other, at most [most]. */
    private fun swap(s: SimState, g: Int, a: Settlement, h: Int, b: Settlement, most: Float) {
        val inA = tally.members(s, g)
        val inB = tally.members(s, h)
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
        for (good in 0 until from.stock.size) {
            if (from.stock[good] < LifeModeRates.LEAST_SWAP || spare(from, inFrom, to, inTo, good) < LifeModeRates.LEAST_SWAP) continue
            val isOre = minerals && good >= Good.COPPER.ordinal && good <= Good.URANIUM.ordinal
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

    /** One try to learn, by watching, something that can be seen and that those of the settlement at [from] know. */
    private fun watch(s: SimState, slot: Int, own: Int, from: Int, ctx: SimContext) {
        val known = knownIn(s, from)
        val nodes = s.tree.nodes
        if (open.size < nodes.size) open = IntArray(nodes.size)
        var count = 0
        for (i in 0 until nodes.size) {
            val node = nodes[i]
            if (node.visible && knownThere[known + node.index / Long.SIZE_BITS] and (1L shl (node.index % Long.SIZE_BITS)) != 0L &&
                !knows(s, slot, node.index) && isReady(s, slot, node)
            ) {
                open[count++] = node.index
            }
        }
        if (count == 0) return
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val node = open[rng.int(count)]
        var practise = 0
        tally.forMembers(s, from) { if (knows(s, it, node)) practise++ }
        val memory = s.humans.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal]
        // The more of them do it, up to twice as likely
        val share = 1 + practise / tally.members(s, from).toFloat()
        val chance = LifeModeRates.IMITATION * (LifeModeRates.IMITATION_MEMORY + memory) * share
        if (rng.chance(chance) && parts.learn(s, slot, node, ctx) && knows(s, slot, node)) {
            // What is learnt today is there to be watched in turn
            if (own < knownAt.size && knownAt[own] == tally.stamp) {
                val at = own * KNOWN_WORDS + node / Long.SIZE_BITS
                knownThere[at] = knownThere[at] or (1L shl (node % Long.SIZE_BITS))
            }
        }
    }

    /** Where in [knownThere] the nodes of the settlement at [g] begin. */
    private fun knownIn(s: SimState, g: Int): Int {
        if (g >= knownAt.size) {
            knownAt = knownAt.copyOf(s.settlements.size * 2)
            knownThere = knownThere.copyOf(s.settlements.size * 2 * KNOWN_WORDS)
        }
        val first = g * KNOWN_WORDS
        if (knownAt[g] != tally.stamp) {
            knownAt[g] = tally.stamp
            knownThere.fill(0L, first, first + KNOWN_WORDS)
            tally.forMembers(s, g) { member ->
                for (w in 0 until KNOWN_WORDS) {
                    knownThere[first + w] = knownThere[first + w] or s.humans.known[member * KNOWN_WORDS + w]
                }
            }
        }
        return first
    }

    private fun isReady(s: SimState, slot: Int, node: TechNode): Boolean {
        for (needed in node.knowledge) if (!knows(s, slot, needed)) return false
        for (i in 0 until node.knowledgeAny.size) {
            var any = false
            for (choice in node.knowledgeAny[i]) if (knows(s, slot, choice)) any = true
            if (!any) return false
        }
        return true
    }

    private companion object {
        const val KEPT_STEPS = 8192
    }
}
