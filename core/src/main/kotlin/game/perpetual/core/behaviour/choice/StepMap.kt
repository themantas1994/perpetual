package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * Where people on foot can step today: dry land and bridges without fire or flood. What was found the day before is compared with the
 * land each morning and mended round the tiles that are not as they were, so it is the same as if it were made anew.
 */
internal class StepMap {
    /** By tile: whether anyone could stand there. */
    var open = BooleanArray(0)
        private set

    /** By tile: a bit for each neighbour, in the order of [DX] and [DY], that a step leads to. */
    var masks = ByteArray(0)
        private set

    /** What a step in each of those directions adds to the index of a tile. */
    val shift = IntArray(8)
    private var side = 0

    /** The tiles that are not as they were, while a day begins. */
    private var changed = IntArray(0)

    fun beginDay(s: SimState) {
        val isNew = side != s.world.side
        if (isNew) resize(s.world.side)
        var count = 0
        for (t in open.indices) {
            val isOpen = canStandOn(s, t)
            if (isOpen == open[t]) continue
            open[t] = isOpen
            changed[count++] = t
        }
        // Looking round each of many tiles costs more than looking at all of them once
        if (isNew || count > open.size / MANY_CHANGED) {
            for (t in masks.indices) masks[t] = maskOf(t)
        } else {
            for (i in 0 until count) forTilesNear(side, changed[i], 1) { masks[it] = maskOf(it) }
        }
    }

    private fun resize(side: Int) {
        this.side = side
        open = BooleanArray(side * side)
        masks = ByteArray(side * side)
        changed = IntArray(side * side)
        for (d in 0 until 8) shift[d] = DY[d] * side + DX[d]
    }

    private fun canStandOn(s: SimState, t: TileIndex): Boolean =
        !isInWater(s, t) && s.world.fireDays[t].toInt() == 0 && s.world.floodDays[t].toInt() == 0

    /** The steps from [t]. As in [isStepOnFoot], nobody squeezes between two closed tiles that touch at a corner. */
    private fun maskOf(t: TileIndex): Byte {
        val x = t % side
        val y = t / side
        var mask = 0
        for (d in 0 until 8) {
            val nx = x + DX[d]
            val ny = y + DY[d]
            if (nx < 0 || ny < 0 || nx >= side || ny >= side || !open[ny * side + nx]) continue
            if (nx == x || ny == y || open[y * side + nx] || open[ny * side + x]) mask = mask or (1 shl d)
        }
        return mask.toByte()
    }

    companion object {
        private const val MANY_CHANGED = 16

        /** The eight neighbours in the order of their index, as [forTilesNear] goes through them. */
        val DX = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        val DY = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

        /** The place in [DX] and [DY] of the neighbour at `(dy + 1) * 3 + dx + 1`, -1 for the tile itself. */
        val DIRECTION = intArrayOf(0, 1, 2, 3, -1, 4, 5, 6, 7)
    }
}
