package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem

class BehaviourSystem(modes: Map<Mode, ModeRule>) : SimSystem {
    override val name: String get() = TODO("B2")

    override fun update(state: SimState, ctx: SimContext): Unit = TODO("B2")
}

/** What one [Mode] of action does. [work] gets the effect of spec 4.6 as `e`. */
interface ModeRule {
    fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean

    fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext)
}

fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = TODO("B2")

fun effect(s: SimState, slot: Int, a: ActionDef): Float = TODO("B2")

fun reachOf(s: SimState, slot: Int): Int = TODO("B2")
