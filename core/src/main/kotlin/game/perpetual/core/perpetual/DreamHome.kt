package game.perpetual.core.perpetual

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * The old home that a Perpetual dreams of (7.4), or -1: the tile whose memories add up to the most feeling, above 0, however the
 * memories weigh. Between equal tiles, the one remembered first. -1 as well for someone ordinary or under 12, and when that tile
 * is more than 40 tiles away.
 */
fun dreamHome(s: SimState, human: Int): TileIndex {
    val h = s.humans
    val slot = h.slotOf(human)
    if (slot < 0 || h.soul[slot] < 0 || s.tick - h.bornTick[slot] < PerpetualRates.DREAM_AGE * Limits.DAYS_PER_YEAR) return -1
    val feelings = checkNotNull(scratch.get())

    @Suppress("UNCHECKED_CAST")
    val memories = (s.minds as Map<Any, Mind>)[feelings.key(human)]?.memories ?: return -1
    val best = feelings.bestTile(memories, s.world.tiles)
    if (best < 0) return -1
    val side = s.world.side
    val here = h.tile[slot]
    val away = maxOf(Math.abs(here % side - best % side), Math.abs(here / side - best / side))
    return if (away <= PerpetualRates.DREAM_REACH) best else -1
}

/** A power of two, well above the most people there can be, so that few ids share a place. */
private const val KEYS = 65_536

/** Scratch space, so that asking allocates nothing. The sums are all zeros between calls. One for each thread. */
private class Feelings {
    private var total = IntArray(0)
    private val keys = arrayOfNulls<Any>(KEYS)

    /** [id] as `minds` wants it, kept so that asking again does not box it again: this is asked for each Perpetual in a tick. */
    fun key(id: Int): Any {
        val at = id and (KEYS - 1)
        val kept = keys[at]
        if (kept != null && kept as Int == id) return kept
        return (id as Any).also { keys[at] = it }
    }

    fun bestTile(memories: List<Memory>, tiles: Int): Int {
        if (total.size < tiles) total = IntArray(tiles)
        for (i in memories.indices) {
            val m = memories[i]
            if (m.tile in 0 until tiles) total[m.tile] += m.feeling.toInt()
        }
        var best = -1
        var most = 0
        for (i in memories.indices) {
            val tile = memories[i].tile
            if (tile in 0 until tiles && total[tile] > most) {
                best = tile
                most = total[tile]
            }
        }
        for (i in memories.indices) {
            val tile = memories[i].tile
            if (tile in 0 until tiles) total[tile] = 0
        }
        return best
    }
}

private val scratch: ThreadLocal<Feelings> = object : ThreadLocal<Feelings>() {
    override fun initialValue() = Feelings()
}
