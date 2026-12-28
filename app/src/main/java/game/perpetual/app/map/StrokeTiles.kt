package game.perpetual.app.map

import game.perpetual.core.contracts.TileIndex
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** The tiles that one stroke of the brush covers on a map of [side] tiles a side. */
internal class StrokeTiles(val side: Int) {
    /** 1 for a covered tile. The render thread reads it after [version]; a tile added in between is drawn in the next frame. */
    val covered = ByteArray(side * side)

    @Volatile
    var version: Int = 0
        private set

    private var count = 0

    /** Moves the brush from one place to another, both in tiles. [radius] 0 is one tile. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, radius: Int) {
        val before = count
        val fromX = floor(x0).toInt()
        val fromY = floor(y0).toInt()
        val dx = floor(x1).toInt() - fromX
        val dy = floor(y1).toInt() - fromY
        val steps = max(abs(dx), abs(dy))
        for (i in 0..steps) {
            val part = if (steps == 0) 0f else i.toFloat() / steps
            stamp(fromX + (dx * part).roundToInt(), fromY + (dy * part).roundToInt(), radius)
        }
        if (count != before) version++
    }

    /** Every covered tile once, in the order of the map. */
    fun tiles(): IntArray {
        val tiles = IntArray(count)
        var n = 0
        for (t: TileIndex in covered.indices) if (covered[t] != 0.toByte()) tiles[n++] = t
        return tiles
    }

    private fun stamp(x: Int, y: Int, radius: Int) {
        for (ty in max(0, y - radius)..minOf(side - 1, y + radius)) {
            for (tx in max(0, x - radius)..minOf(side - 1, x + radius)) {
                if ((tx - x) * (tx - x) + (ty - y) * (ty - y) > radius * radius) continue
                val tile = ty * side + tx
                if (covered[tile] == 0.toByte()) {
                    covered[tile] = 1
                    count++
                }
            }
        }
    }
}
