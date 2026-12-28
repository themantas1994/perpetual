package game.perpetual.core.world

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody

fun canBreathe(air: Air): Boolean = TODO("A3")

fun canBurn(s: SimState, t: TileIndex): Boolean = TODO("A3")

fun fuelAt(s: SimState, t: TileIndex): Float = TODO("A3")

fun poisonAt(s: SimState, t: TileIndex): Float = TODO("A3")

fun growthFactor(s: SimState, t: TileIndex): Float = TODO("A3")

fun effectiveWarmth(s: SimState, t: TileIndex): Float = TODO("A3")

fun waterHarm(b: WaterBody): Float = TODO("A3")
