package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** What discovery asks of `behaviour`, which B2 builds. Tests give answers of their own. */
internal interface DiscoveryParts {
    /** How far they can fetch from, in tiles. */
    fun reachOf(s: SimState, slot: Int): Int

    /** How much a purpose presses, from 0 to 100. */
    fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float
}

/** The game's own. */
internal object BuiltDiscoveryParts : DiscoveryParts {
    override fun reachOf(s: SimState, slot: Int): Int = game.perpetual.core.behaviour.reachOf(s, slot)

    override fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float =
        game.perpetual.core.behaviour.needFor(s, slot, p, ctx)
}
