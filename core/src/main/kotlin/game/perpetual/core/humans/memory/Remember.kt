package game.perpetual.core.humans

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** The mind of a person, made if it is missing. */
internal fun mindOf(s: SimState, id: Int): Mind = s.minds.getOrPut(id) { Mind(ArrayList(), ArrayList(), IntArray(0)) }

/**
 * Gives a living person a memory (spec 4.15). An ordinary person keeps [Limits.ORDINARY_MEMORIES]; the lightest go first, and between
 * equal weights the oldest. A Perpetual keeps every memory. Nothing happens for someone who is not alive.
 */
fun remember(s: SimState, human: Int, m: Memory) {
    val slot = s.humans.slotOf(human)
    if (slot < 0) return
    keep(mindAt(s, slot) ?: mindOf(s, human), s.humans.soul[slot], m)
}

/** [remember] with the mind already looked up: [mind] and [soul] are those of a living person. */
internal fun keep(mind: Mind, soul: Int, m: Memory) {
    mind.memories.add(m)
    if (soul < 0) keepLimit(mind.memories, Limits.ORDINARY_MEMORIES)
}

/** The total feeling of a person's memories of a tile (spec 4.15). Weights do not count. 0 when there are none. */
fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float {
    val slot = s.humans.slotOf(human)
    val list = (if (slot >= 0) mindAt(s, slot) else s.minds[human])?.memories ?: return 0f
    var total = 0f
    // By index: an iterator for every question is an allocation wherever the compiler does not do away with it
    for (i in list.indices) if (list[i].tile == tile) total += list[i].feeling.toFloat()
    return total
}

/** Drops the lightest memories until [limit] are left. Between equal weights the oldest goes first. */
internal fun keepLimit(list: ArrayList<Memory>, limit: Int) {
    while (list.size > limit) list.removeAt(lightest(list))
}

/** The index of the lightest memory; between equal weights the first, which is the oldest. */
internal fun lightest(list: List<Memory>): Int {
    var best = 0
    for (i in 1 until list.size) if (list[i].weight < list[best].weight) best = i
    return best
}
