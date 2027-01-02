package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState

/**
 * Who holds each node: living people, souls between lives and readable records (spec 5.11). Counted anew each day and set against
 * `SimState.nodeState`, which is saved, so that each loss is told once.
 */
internal class Holders {
    private val living = LongArray(KNOWN_LONGS)
    private val others = LongArray(KNOWN_LONGS)

    /** For each node the tile of a record of it, -1 for none. */
    private var recordAt = IntArray(0)

    fun count(s: SimState, ctx: SimContext, lostAt: IntArray) {
        if (recordAt.size != s.tree.nodes.size) recordAt = IntArray(s.tree.nodes.size)
        people(s)
        souls(s)
        records(s, ctx)
        for (node in s.tree.nodes.indices) {
            val word = node / Long.SIZE_BITS
            val bit = 1L shl node
            val now = when {
                living[word] and bit != 0L -> HELD_BY_THE_LIVING
                others[word] and bit != 0L -> HELD_ONLY_BY_SOULS_OR_RECORDS
                else -> HELD_BY_NOBODY
            }
            val was = s.nodeState[node]
            if (now == was) continue
            s.nodeState[node] = now
            if (now == HELD_BY_NOBODY) {
                tell(s, ctx, EventKind.KNOWLEDGE_LOST, node, lostAt[node])
            } else if (now == HELD_ONLY_BY_SOULS_OR_RECORDS && was == HELD_BY_THE_LIVING) {
                tell(s, ctx, EventKind.KNOWLEDGE_DORMANT, node, recordAt[node])
            }
        }
    }

    private fun people(s: SimState) {
        val h = s.humans
        living.fill(0)
        for (slot in 0 until h.count) for (word in 0 until KNOWN_LONGS) living[word] = living[word] or h.known[slot * KNOWN_LONGS + word]
    }

    /** A soul whose `waitingSince` is set is in no born body: it waits, or is on its way in a womb. */
    private fun souls(s: SimState) {
        others.fill(0)
        for (i in s.souls.indices) {
            val soul = s.souls[i]
            if (soul.waitingSince < 0) continue
            for (word in 0 until minOf(KNOWN_LONGS, soul.known.size)) others[word] = others[word] or soul.known[word]
        }
    }

    /** A digital record can be read only where there is power. */
    private fun records(s: SimState, ctx: SimContext) {
        recordAt.fill(-1)
        for (i in s.records.indices) {
            val record = s.records[i]
            if (record.material == RecordMaterial.DIGITAL && ctx.resources.mask(record.tile, KnowledgeRates.POWER_REACH) and POWER == 0) {
                continue
            }
            others[record.node / Long.SIZE_BITS] = others[record.node / Long.SIZE_BITS] or (1L shl record.node)
            if (recordAt[record.node] < 0) recordAt[record.node] = record.tile
        }
    }

    private fun tell(s: SimState, ctx: SimContext, kind: EventKind, node: Int, tile: Int) {
        ctx.events += SimEvent(s.tick, kind, tile = tile, tag = s.tree.nodes[node].id, keep = true)
    }

    private companion object {
        val POWER = 1 shl ResourceTag.POWER.ordinal
    }
}
