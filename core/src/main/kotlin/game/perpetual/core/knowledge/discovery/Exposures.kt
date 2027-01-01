package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.materialAt

/** Notes what is seen within 3 tiles and what is under their feet. Called when they change tile. */
fun lookAround(s: SimState, slot: Int) {
    val world = s.world
    val side = world.side
    val here = s.humans.tile[slot]
    val water = world.water
    val land = world.material
    val minedAway = world.mined
    val seen = s.humans.bestSeen
    val first = slot * SENSES
    val range = DiscoveryRates.SEEING_RANGE
    // The materials seen in this look, a bit for each id. Few kinds lie within a few tiles, and each is noted once
    var a = 0L
    var b = 0L
    var c = 0L
    var d = 0L
    var last = -1
    for (y in maxOf(0, here / side - range)..minOf(side - 1, here / side + range)) {
        for (t in y * side + maxOf(0, here % side - range)..y * side + minOf(side - 1, here % side + range)) {
            if (water[t].toInt() != 0) continue
            val id = land[t].toInt() and 0xFF
            val mined = minedAway[t].toInt()
            if (mined == 0) {
                if (id == last) continue
                last = id
                val bit = 1L shl id
                val before: Long
                when (id / Long.SIZE_BITS) {
                    0 -> before = a.also { a = a or bit }
                    1 -> before = b.also { b = b or bit }
                    2 -> before = c.also { c = c or bit }
                    else -> before = d.also { d = d or bit }
                }
                if (before and bit != 0L) continue
            }
            note(seen, first, world.materials[id], mined)
        }
    }
    handle(s, slot, here)
}

/** Notes the land of a [tile] that they dug or worked. */
fun handle(s: SimState, slot: Int, tile: TileIndex) {
    val world = s.world
    if (world.water[tile].toInt() != 0) return
    note(s.humans.bestHandled, slot * SENSES, materialAt(s, tile), world.mined[tile].toInt())
}

/** Counts a stranger met for the people in slots [a] and [b], if they are new to each other. */
fun meet(s: SimState, a: Int, b: Int) {
    val h = s.humans
    if (a == b) return
    if (!hasMet(h, a, h.id[b])) greet(h, a, h.id[b])
    if (!hasMet(h, b, h.id[a])) greet(h, b, h.id[a])
}

internal fun hasMet(h: Humans, slot: Int, other: Int): Boolean {
    val bit = other and MET_BITS - 1
    return h.met[slot * MET_LONGS + bit / Long.SIZE_BITS] and (1L shl bit) != 0L
}

/** Whether nobody can be new to them any more: everyone looks like someone they met. */
internal fun hasMetAll(h: Humans, slot: Int): Boolean {
    for (at in slot * MET_LONGS until (slot + 1) * MET_LONGS) if (h.met[at] != -1L) return false
    return true
}

private fun greet(h: Humans, slot: Int, other: Int) {
    val bit = other and MET_BITS - 1
    val at = slot * MET_LONGS + bit / Long.SIZE_BITS
    h.met[at] = h.met[at] or (1L shl bit)
    count(h, slot, Counter.STRANGERS_MET, 1)
}

/** Adds to a lifetime counter, which stops at the most it can hold. */
internal fun count(h: Humans, slot: Int, counter: Counter, more: Int) {
    val at = slot * COUNTERS + counter.ordinal
    h.experience[at] = minOf(Short.MAX_VALUE.toInt(), h.experience[at] + more).toShort()
}

private fun note(best: ByteArray, first: Int, material: Material, mined: Int) {
    keep(best, first + HARDNESS, material.hardness)
    keep(best, first + EDGE, material.edge)
    keep(best, first + FERTILITY, material.fertility)
    keep(best, first + POISON, material.poison)
    keep(best, first + FUEL, material.fuel)
    val left = 1 - mined / 100f
    for (i in 0 until DEPOSITS) {
        val richness = material.deposits[i]
        if (richness > 0f) keep(best, first + FIRST_DEPOSIT + i, richness * left)
    }
    keep(best, first + HARD_AND_EDGED, minOf(material.hardness, material.edge))
}

private fun keep(best: ByteArray, at: Int, value: Float) {
    val tenths = (value * 10 + ROUNDING).toInt()
    if (tenths > best[at]) best[at] = tenths.toByte()
}

/** Entries of `bestSeen` and `bestHandled` for one person, and their order (spec 13.1). */
internal const val SENSES = 18
internal const val HARDNESS = 0
internal const val EDGE = 1
internal const val FERTILITY = 2
internal const val POISON = 3
internal const val FUEL = 4
internal const val FIRST_DEPOSIT = 5
internal const val HARD_AND_EDGED = 17

/** Makes 2.3, which a float holds as a little less, 23 tenths. A value is otherwise rounded down, so it never counts as more. */
internal const val ROUNDING = 0.001f

private val DEPOSITS = Deposit.entries.size
private val COUNTERS = Counter.entries.size
private const val MET_BITS = 512
private const val MET_LONGS = MET_BITS / Long.SIZE_BITS
