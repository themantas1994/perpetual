package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex

/** The signs of each block of 8 x 8 tiles, for this window of 30 days and the one before (spec 5.3). They live in [SimState.signs]. */
class PhenomenonSigns(state: SimState) : Signs {
    private val signs = state.signs
    private val side = state.spec.side
    private val across = blocksAcross(side)

    override fun raise(tile: TileIndex, phenomenon: Int) {
        val at = blockAt(tile, side, across) * WINDOWS
        signs[at] = signs[at] or (1L shl phenomenon)
    }

    /** A bit for each phenomenon of the last two windows in the block of [tile] and the 8 around it. */
    override fun near(tile: TileIndex): Long {
        val x = tile % side / Limits.BLOCK
        val y = tile / side / Limits.BLOCK
        var found = 0L
        for (by in maxOf(0, y - 1)..minOf(across - 1, y + 1)) {
            for (bx in maxOf(0, x - 1)..minOf(across - 1, x + 1)) {
                val at = (by * across + bx) * WINDOWS
                found = found or signs[at] or signs[at + 1]
            }
        }
        return found
    }

    override fun roll(tick: Tick) {
        for (at in signs.indices step WINDOWS) {
            signs[at + 1] = signs[at]
            signs[at] = 0
        }
    }
}

/** Each block has two masks in [SimState.signs]: this window, then the one before. */
internal const val WINDOWS = 2

internal fun blocksAcross(side: Int): Int = (side + Limits.BLOCK - 1) / Limits.BLOCK

internal fun blockAt(tile: TileIndex, side: Int, across: Int): Int {
    // One division: this runs for every person and animal, every day
    val y = tile / side
    return y / Limits.BLOCK * across + (tile - y * side) / Limits.BLOCK
}
