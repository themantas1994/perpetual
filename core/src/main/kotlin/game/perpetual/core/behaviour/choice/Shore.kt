package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** How far each tile is from land, for those who sail. It is worked out on the days on which somebody asks. */
internal class Shore {
    private var distances = ByteArray(0)
    private var known = false

    fun beginDay() {
        known = false
    }

    fun distance(s: SimState, t: TileIndex): Int {
        if (!known) measure(s)
        return at(t)
    }

    private fun at(t: TileIndex): Int = distances[t].toInt() and 0xFF

    /** Two passes over the map: each tile is one further from land than its nearest neighbour. */
    private fun measure(s: SimState) {
        known = true
        val side = s.world.side
        if (distances.size != s.world.tiles) distances = ByteArray(s.world.tiles)
        for (t in 0 until s.world.tiles) {
            var least = if (s.world.water[t].toInt() == 0) 0 else FAR
            if (least > 0) forTilesNear(side, t, 1) { if (it < t) least = minOf(least, at(it) + 1) }
            distances[t] = least.toByte()
        }
        for (t in s.world.tiles - 1 downTo 0) {
            var least = at(t)
            if (least > 0) forTilesNear(side, t, 1) { if (it > t) least = minOf(least, at(it) + 1) }
            distances[t] = least.toByte()
        }
    }

    private companion object {
        /** Further than any water reaches; one more still fits into a byte. */
        const val FAR = 254
    }
}
