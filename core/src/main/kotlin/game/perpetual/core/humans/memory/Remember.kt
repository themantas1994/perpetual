package game.perpetual.core.humans

import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

fun remember(s: SimState, human: Int, m: Memory): Unit = TODO("B8")

/** The total feeling of a person's memories of a tile (spec 4.15). */
fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float = TODO("B8")
