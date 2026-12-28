package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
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

fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = TODO("B2")

fun effect(s: SimState, slot: Int, a: ActionDef): Float = TODO("B2")

fun reachOf(s: SimState, slot: Int): Int = TODO("B2")

/** From 0 to 100 (spec 4.5). */
fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float = TODO("B2")

/** The best effect of this [mode] that they can have now, 0 for none. */
fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext): Float = TODO("B2")
