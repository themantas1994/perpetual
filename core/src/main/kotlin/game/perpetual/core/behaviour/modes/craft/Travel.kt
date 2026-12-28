package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** `1 + E/2` of MOVE_FAST. */
fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float = TODO("B4")

/** Tiles a day, 0 if they cannot cross water. */
fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float = TODO("B4")

/** How many tiles from land they can go. */
fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int = TODO("B4")
