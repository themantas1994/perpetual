package game.perpetual.core.humans

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex

fun conceptionFactor(livingPlusUnborn: Int): Float = TODO("B5")

fun createHuman(s: SimState, tile: TileIndex, sex: Sex, bornTick: Tick, genes: Genes, mother: Int, father: Int, ctx: SimContext): Int =
    TODO("B5")

fun kill(s: SimState, id: Int, cause: DeathCause, ctx: SimContext): Unit = TODO("B5")

object PopulationCap {
    fun tryReserve(s: SimState, count: Int): Boolean = TODO("B5")
}
