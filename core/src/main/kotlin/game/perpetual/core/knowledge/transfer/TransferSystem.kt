package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait

/**
 * What happens to knowledge each day (spec 5.7 to 5.11): records wear, the loss of a node is told, and a thirtieth of the people,
 * on the same days as their discovery check, forget a little of what they have not used, copy what they see others do and read
 * what stands near them.
 */
class TransferSystem internal constructor(private val parts: DiscoveryParts) : SimSystem {
    constructor() : this(BuiltDiscoveryParts)

    override val name: String = "transfer"

    // Scratch space: nothing in here is needed on the next day
    private val records = RecordWear()
    private val holders = Holders()
    private val watching = Watching()
    private val reading = Reading()

    /** The nodes that the person whose turn it is has picked up today. */
    private val found = LongArray(KNOWN_LONGS)

    override fun update(state: SimState, ctx: SimContext) {
        records.wear(state, ctx)
        holders.count(state, ctx, records.lostAt)

        val h = state.humans
        val first = state.tick % DiscoveryRates.CHECK_EVERY
        if (first >= h.count) return
        val facts = transferFacts(state.tree)
        val rng = ctx.rng(Stream.KNOWLEDGE)
        watching.look(state, facts, first)
        reading.gather(state, facts)
        var slot = first
        while (slot < h.count) {
            if (h.health[slot] > 0f && h.soul[slot] < 0) fade(state, slot)
            if (isPresent(state, slot)) {
                found.fill(0)
                watching.copy(state, facts, slot, ctx, rng, parts, found)
                reading.read(state, facts, slot, ctx, rng, parts, found)
                // Only now, so that one check does not take a node and the one after it
                keep(state, slot, ctx)
            }
            slot += DiscoveryRates.CHECK_EVERY
        }
    }

    /** What has not been used for a year is a little less sure (spec 5.8). Not for a Perpetual. */
    private fun fade(s: SimState, slot: Int) {
        val h = s.humans
        val loss = KnowledgeRates.FADE * (KnowledgeRates.FADE_CENTRE - h.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal])
        val now = useUnit(s.tick).toInt()
        val first = slot * s.tree.nodes.size
        for (word in 0 until KNOWN_LONGS) {
            var bits = h.known[slot * KNOWN_LONGS + word]
            while (bits != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                val skill = h.skill[first + node].toInt()
                // The count of units runs round in 16 bits
                if (skill <= KnowledgeRates.FADE_FLOOR) continue
                if ((now - h.lastUsed[first + node]) and UNSIGNED < KnowledgeRates.UNUSED_UNITS) continue
                h.skill[first + node] = maxOf(KnowledgeRates.FADE_FLOOR, skill - wholePoints(s, slot, node, loss)).toByte()
            }
        }
    }

    private fun keep(s: SimState, slot: Int, ctx: SimContext) {
        for (word in 0 until KNOWN_LONGS) {
            var bits = found[word]
            while (bits != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                acquire(s, slot, node)
                ctx.events += lessonEvent(s, slot, -1, node)
            }
        }
    }

    private companion object {
        const val UNSIGNED = 0xFFFF
    }
}

/** With [chance], and if they can take it and have its needs within reach, puts [node] among what they found. */
internal fun tryCopy(
    s: SimState,
    facts: TransferFacts,
    slot: Int,
    node: Int,
    chance: Float,
    ctx: SimContext,
    rng: Rng,
    parts: DiscoveryParts,
    found: LongArray,
) {
    // The draw comes first: most fail it, and then nothing more is looked up
    if (!rng.chance(chance) || !canTake(s, facts, slot, node)) return
    if (!meetsNeeds(s, slot, s.tree.nodes[node], ctx, parts)) return
    found[node / Long.SIZE_BITS] = found[node / Long.SIZE_BITS] or (1L shl node)
}
