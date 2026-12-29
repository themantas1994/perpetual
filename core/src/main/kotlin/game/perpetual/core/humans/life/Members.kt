package game.perpetual.core.humans

import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** Whether the person in [slot] knows the node with this index. */
internal fun SimState.knows(slot: Int, node: Int): Boolean = humans.known[slot * 6 + node / 64] and (1L shl (node % 64)) != 0L

/**
 * The best effect of [mode] among the living members of each settlement (spec 4.11, 4.12). It asks everyone once, when the first
 * settlement is asked for, so make one for a day and drop it.
 */
internal class BestOfSettlement(private val mode: Mode, private val calls: LifeCalls) {
    private var best: MutableMap<Int, Float>? = null

    /** 0 for nobody, and for no settlement. */
    fun of(s: SimState, settlement: Int, ctx: SimContext): Float {
        if (settlement < 0) return 0f
        return (best ?: ask(s, ctx).also { best = it })[settlement] ?: 0f
    }

    private fun ask(s: SimState, ctx: SimContext): MutableMap<Int, Float> {
        val found = mutableMapOf<Int, Float>()
        val nodes = s.tree.actions.filter { it.mode == mode }.map { it.givenBy }.toIntArray()
        if (nodes.isEmpty()) return found
        val h = s.humans
        for (slot in 0 until h.count) {
            val town = h.settlement[slot]
            // Only those who know such an action are asked, which saves almost all of the work
            if (town < 0 || nodes.none { s.knows(slot, it) }) continue
            val effect = calls.bestEffect(s, slot, mode, ctx)
            if (effect > (found[town] ?: 0f)) found[town] = effect
        }
        return found
    }
}
