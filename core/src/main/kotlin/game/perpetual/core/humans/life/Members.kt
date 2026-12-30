package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** Whether the person in [slot] knows the node with this index. */
internal fun SimState.knows(slot: Int, node: Int): Boolean = humans.known[slot * 6 + node / 64] and (1L shl (node % 64)) != 0L

/** Where the settlement [id] stands in `settlements`, which is in id order, or -1. */
private fun SimState.positionOf(id: Int): Int {
    var low = 0
    var high = settlements.size - 1
    while (low <= high) {
        val middle = (low + high) / 2
        val found = settlements[middle].id
        if (found == id) return middle
        if (found < id) low = middle + 1 else high = middle - 1
    }
    return -1
}

/**
 * The best effect of [mode] among the living members of each settlement (spec 4.11, 4.12). Everyone is asked in one pass, when the
 * first settlement is asked for, and the answers hold until [forget]. Call that every day.
 */
internal class BestOfSettlement(private val mode: Mode, private val calls: LifeCalls) {
    /** By position in `settlements`. */
    private val best = FloatArray(Limits.MAX_SETTLEMENTS)
    private var asked = false

    fun forget() {
        asked = false
    }

    /** 0 for nobody, and for no settlement. */
    fun of(s: SimState, settlement: Int, ctx: SimContext): Float {
        val at = s.positionOf(settlement)
        if (at < 0) return 0f
        if (!asked) ask(s, ctx)
        return best[at]
    }

    private fun ask(s: SimState, ctx: SimContext) {
        asked = true
        best.fill(0f)
        val nodes = s.tree.actions.filter { it.mode == mode }.map { it.givenBy }.toIntArray()
        if (nodes.isEmpty()) return
        val h = s.humans
        for (slot in 0 until h.count) {
            // Only those who know such an action are asked, which saves almost all of the work
            if (h.settlement[slot] < 0 || !knowsAny(s, slot, nodes)) continue
            val at = s.positionOf(h.settlement[slot])
            if (at >= 0) best[at] = maxOf(best[at], calls.bestEffect(s, slot, mode, ctx))
        }
    }

    private fun knowsAny(s: SimState, slot: Int, nodes: IntArray): Boolean {
        for (node in nodes) if (s.knows(slot, node)) return true
        return false
    }
}

/**
 * Which settlements have a member who can do an action now. As [BestOfSettlement], it asks in one pass and holds the answers until
 * [forget].
 */
internal class AnyInSettlement(private val actionId: String, private val calls: LifeCalls) {
    /** By position in `settlements`. */
    private val able = BooleanArray(Limits.MAX_SETTLEMENTS)
    private var asked = false

    fun forget() {
        asked = false
    }

    fun at(s: SimState, settlement: Int, ctx: SimContext): Boolean {
        val at = s.positionOf(settlement)
        if (at < 0) return false
        if (!asked) ask(s, ctx)
        return able[at]
    }

    private fun ask(s: SimState, ctx: SimContext) {
        asked = true
        able.fill(false)
        val action: ActionDef = s.tree.actions.firstOrNull { it.id == actionId } ?: return
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.settlement[slot] < 0 || !s.knows(slot, action.givenBy)) continue
            val at = s.positionOf(h.settlement[slot])
            if (at >= 0 && !able[at]) able[at] = calls.canDo(s, slot, action, ctx)
        }
    }
}
