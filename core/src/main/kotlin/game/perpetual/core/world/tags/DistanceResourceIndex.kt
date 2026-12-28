package game.perpetual.core.world

import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

class DistanceResourceIndex : ResourceIndex {
    override fun rebuild(state: SimState): Unit = TODO("A3")

    override fun rebuildNear(state: SimState, tiles: IntArray): Unit = TODO("A3")

    override fun distance(tag: ResourceTag, tile: TileIndex): Int = TODO("A3")

    override fun mask(tile: TileIndex, reach: Int): Int = TODO("A3")

    override fun restore(state: SimState): Unit = TODO("A3")
}
