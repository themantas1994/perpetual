package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * The signs that each block shows already in this window. One that is there need not be looked for again, which saves most of the
 * work. Read anew from the state every day.
 */
internal class DaySigns {
    private var side = 0
    private var shown = LongArray(0)
    var across = 0
        private set

    fun begin(s: SimState) {
        side = s.world.side
        across = blocksAcross(side)
        if (shown.size != across * across) shown = LongArray(across * across)
        for (block in shown.indices) shown[block] = s.signs[block * WINDOWS]
    }

    fun blockOf(tile: TileIndex): Int = blockAt(tile, side, across)

    fun isNew(block: Int, p: Phenomenon): Boolean = shown[block] and (1L shl p.ordinal) == 0L

    /** Whether the block shows every one of these already, a bit for each phenomenon. */
    fun hasAll(block: Int, bits: Long): Boolean = shown[block] and bits == bits

    fun raise(ctx: SimContext, block: Int, tile: TileIndex, p: Phenomenon) {
        if (!isNew(block, p)) return
        shown[block] = shown[block] or (1L shl p.ordinal)
        ctx.signs.raise(tile, p.ordinal)
    }

    /** What the whole world sees. */
    fun raiseEverywhere(ctx: SimContext, p: Phenomenon) {
        for (block in shown.indices) raise(ctx, block, firstTile(block), p)
    }

    fun firstTile(block: Int): TileIndex = block / across * Limits.BLOCK * side + block % across * Limits.BLOCK
}
