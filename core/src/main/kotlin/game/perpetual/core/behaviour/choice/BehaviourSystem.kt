package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.TileIndex

class BehaviourSystem(modes: Map<Mode, ModeRule>) : SimSystem {
    override val name: String get() = TODO("B2")

    override fun update(state: SimState, ctx: SimContext): Unit = TODO("B2")
}

/** What one [Mode] of action does. [work] gets the effect of spec 4.6 as `e`. */
interface ModeRule {
    fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean

    fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext)

    /** Where to work, -1 if there is nothing to do. */
    fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex
}
