package game.perpetual.core.knowledge

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** Notes what is seen within 3 tiles and what is under their feet. Called when they change tile. */
fun lookAround(s: SimState, slot: Int): Unit = TODO("B10")

/** Notes the land of a [tile] that they dug or worked. */
fun handle(s: SimState, slot: Int, tile: TileIndex): Unit = TODO("B10")

/** Counts a stranger met for the people in slots [a] and [b], if they are new to each other. */
fun meet(s: SimState, a: Int, b: Int): Unit = TODO("B10")
