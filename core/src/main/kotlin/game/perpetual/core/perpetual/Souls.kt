package game.perpetual.core.perpetual

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TileIndex

fun onDeath(s: SimState, id: Int, cause: DeathCause, ctx: SimContext): Unit = TODO("B12")

fun claimSoul(s: SimState): Int = TODO("B12")

fun releaseSoul(s: SimState, soul: Int): Unit = TODO("B12")

fun inhabit(s: SimState, child: Int, soul: Int): Unit = TODO("B12")

fun bodyCan(s: SimState, slot: Int, n: TechNode): Boolean = TODO("B12")

fun setPerpetual(s: SimState, human: Int, value: Boolean, ctx: SimContext): Unit = TODO("B12")

/** The old home that a reborn person dreams of, -1 for none (spec 7.4). */
fun dreamHome(s: SimState, human: Int): TileIndex = TODO("B12")
