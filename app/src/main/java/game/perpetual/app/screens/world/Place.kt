package game.perpetual.app.screens.world

import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import kotlin.math.abs
import kotlin.math.max

/** Something and the tile it is on. */
data class Place(val ref: Ref, val tile: TileIndex)

/** For TalkBack (spec 10.11): the living person nearest to [from], or null if there is nobody. */
fun nearestPerson(s: SimState, from: TileIndex): Place? {
    var best = -1
    var bestAway = Long.MAX_VALUE
    for (slot in 0 until s.humans.count) {
        val away = away(s, from, s.humans.tile[slot])
        if (away < bestAway) {
            best = slot
            bestAway = away
        }
    }
    return if (best < 0) null else Place(Ref.Human(s.humans.id[best]), s.humans.tile[best])
}

/** The settlement whose home is nearest to [from], or null if there is none. */
fun nearestSettlement(s: SimState, from: TileIndex): Place? =
    s.settlements.minByOrNull { away(s, from, it.home) }?.let { Place(Ref.Settlement(it.id), it.home) }

/** The distance of the game (Chebyshev) first, and of equal ones the shorter straight line. */
private fun away(s: SimState, a: TileIndex, b: TileIndex): Long {
    val side = s.world.side
    val x = abs(a % side - b % side)
    val y = abs(a / side - b / side)
    return (max(x, y).toLong() shl 32) + (x.toLong() * x + y.toLong() * y)
}
