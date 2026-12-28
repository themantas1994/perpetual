package game.perpetual.core.humans

import game.perpetual.core.contracts.SimState

/** Changes the bond in both directions. Makes a FRIEND bond if there is none. */
fun changeBond(s: SimState, a: Int, b: Int, by: Float): Unit = TODO("B8")

/** The strength of the bond, 0 if there is none. */
fun bondBetween(s: SimState, a: Int, b: Int): Float = TODO("B8")
