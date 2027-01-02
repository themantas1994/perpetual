package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState

/**
 * Which tiles are joined by a way on foot, fire and flood aside. Two tiles with different numbers have none, which saves a long search
 * for it. It depends on water and bridges alone and is worked out again only on a day when they have changed.
 */
internal class JoinedLand {
    /** By tile: the number of the land it belongs to, 0 for water. */
    private var land = IntArray(0)
    private var isDry = BooleanArray(0)
    private var queue = IntArray(0)

    fun beginDay(s: SimState) {
        val tiles = s.world.tiles
        var same = isDry.size == tiles
        if (!same) {
            isDry = BooleanArray(tiles)
            land = IntArray(tiles)
            queue = IntArray(tiles)
        }
        for (t in 0 until tiles) {
            val dry = !isInWater(s, t)
            if (isDry[t] != dry) {
                isDry[t] = dry
                same = false
            }
        }
        if (!same) number(s)
    }

    /** The number of the land that [tile] belongs to, from 1 up, 0 for water. */
    fun of(tile: Int): Int = land[tile]

    /** False if nobody can walk from [a] to [b]. For water it says nothing. */
    fun mayJoin(a: Int, b: Int): Boolean = land[a] == land[b] || land[a] == 0 || land[b] == 0

    private fun number(s: SimState) {
        land.fill(0)
        var lands = 0
        for (start in land.indices) {
            if (land[start] != 0 || !isDry[start]) continue
            land[start] = ++lands
            queue[0] = start
            var next = 0
            var met = 1
            while (next < met) {
                val here = queue[next++]
                forTilesNear(s.world.side, here, 1) { t ->
                    if (land[t] == 0 && isStepOnFoot(s, here, t)) {
                        land[t] = lands
                        queue[met++] = t
                    }
                }
            }
        }
    }
}
