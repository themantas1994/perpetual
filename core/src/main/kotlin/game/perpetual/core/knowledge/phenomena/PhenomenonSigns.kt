package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex

/** Reads and writes `state.signs`. */
class PhenomenonSigns(state: SimState) : Signs {
    override fun raise(tile: TileIndex, phenomenon: Int): Unit = TODO("B10")

    override fun near(tile: TileIndex): Long = TODO("B10")

    override fun roll(tick: Tick): Unit = TODO("B10")
}
