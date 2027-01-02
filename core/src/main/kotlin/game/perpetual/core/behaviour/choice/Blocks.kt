package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.TileIndex

/** The blocks of 8 x 8 tiles of a map with this [side] (spec 1.7). */
internal class Blocks(val side: Int) {
    private val across = (side + Limits.BLOCK - 1) / Limits.BLOCK
    val count: Int = across * across

    fun of(tile: TileIndex): Int = tile / side / Limits.BLOCK * across + tile % side / Limits.BLOCK

    /** The blocks that have a tile within [range] of [tile]. */
    inline fun forNear(tile: TileIndex, range: Int, action: (Int) -> Unit) {
        val x = tile % side
        val y = tile / side
        for (by in maxOf(0, y - range) / Limits.BLOCK..minOf(side - 1, y + range) / Limits.BLOCK) {
            for (bx in maxOf(0, x - range) / Limits.BLOCK..minOf(side - 1, x + range) / Limits.BLOCK) action(block(bx, by))
        }
    }

    fun block(x: Int, y: Int): Int = y * across + x
}
