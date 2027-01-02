package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait

/**
 * Imitation (spec 5.7): what can be seen done today, in the blocks of those whose turn it is, and what they copy of it. Made anew
 * each day, in arrays that are used again.
 */
internal class Watching {
    /** The row of each block that has a watcher today, -1 for the others. */
    private var rowOf = IntArray(0)

    /** `row * 6`: the nodes seen in the block. */
    private var seen = LongArray(0)

    /** `row * nodes + node`: how many are seen at it. Only meaningful where the bit of [seen] is set. */
    private var practitioners = IntArray(0)
    private var nodes = 0
    private var across = 0

    fun look(s: SimState, facts: TransferFacts, first: Int) {
        val h = s.humans
        across = (s.world.side + Limits.BLOCK - 1) / Limits.BLOCK
        if (rowOf.size != across * across) rowOf = IntArray(across * across)
        rowOf.fill(-1)
        var rows = 0
        var slot = first
        while (slot < h.count) {
            if (isPresent(s, slot)) {
                val block = blockOf(s, slot)
                if (rowOf[block] < 0) rowOf[block] = rows++
            }
            slot += DiscoveryRates.CHECK_EVERY
        }
        nodes = s.tree.nodes.size
        if (seen.size < rows * KNOWN_LONGS || practitioners.size < rows * nodes) {
            val room = minOf(across * across, rows + rows / 2 + ROOM)
            seen = LongArray(room * KNOWN_LONGS)
            practitioners = IntArray(room * nodes)
        }
        seen.fill(0, 0, rows * KNOWN_LONGS)

        for (other in 0 until h.count) {
            val action = h.doing[other] - Instinct.entries.size
            if (action < 0 || action >= facts.shows.size || !isPresent(s, other)) continue
            val row = rowOf[blockOf(s, other)]
            if (row < 0) continue
            for (node in facts.shows[action]) {
                if (!knowsNode(h, other, node)) continue
                val word = row * KNOWN_LONGS + node / Long.SIZE_BITS
                val bit = 1L shl node
                val at = row * nodes + node
                practitioners[at] = if (seen[word] and bit == 0L) 1 else practitioners[at] + 1
                seen[word] = seen[word] or bit
            }
        }
    }

    fun copy(s: SimState, facts: TransferFacts, slot: Int, ctx: SimContext, rng: Rng, parts: DiscoveryParts, found: LongArray) {
        val h = s.humans
        val row = rowOf[blockOf(s, slot)]
        if (row < 0) return
        val chance = KnowledgeRates.IMITATION_CHANCE *
            (KnowledgeRates.MEMORY_BASE + h.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal])
        for (word in 0 until KNOWN_LONGS) {
            var bits = seen[row * KNOWN_LONGS + word] and h.known[slot * KNOWN_LONGS + word].inv()
            while (bits != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                val others = practitioners[row * nodes + node] - 1
                val factor = minOf(KnowledgeRates.MOST_PRACTITIONERS, 1 + KnowledgeRates.PER_PRACTITIONER * others)
                tryCopy(s, facts, slot, node, chance * factor, ctx, rng, parts, found)
            }
        }
    }

    private fun blockOf(s: SimState, slot: Int): Int {
        val tile = s.humans.tile[slot]
        return tile / s.world.side / Limits.BLOCK * across + tile % s.world.side / Limits.BLOCK
    }

    private companion object {
        const val ROOM = 16
    }
}
