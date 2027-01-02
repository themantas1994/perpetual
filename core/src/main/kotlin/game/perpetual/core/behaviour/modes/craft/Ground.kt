package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** Longs of `Humans.known` for each person. */
internal const val KNOWN_WORDS = 6

/** Float sums of worker-days end a hair above zero. */
internal const val DONE = 0.001f

internal fun knows(s: SimState, slot: Int, node: Int): Boolean = node >= 0 &&
    s.humans.known[slot * KNOWN_WORDS + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

internal fun tilesBetween(side: Int, a: TileIndex, b: TileIndex): Int =
    maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))

internal fun isLand(s: SimState, t: TileIndex): Boolean = s.world.water[t].toInt() == 0

/** Without a site, a fire or a flood. */
internal fun isClear(s: SimState, t: TileIndex): Boolean = s.world.siteType[t].toInt() == SiteType.NONE.ordinal &&
    s.world.fireDays[t].toInt() == 0 &&
    s.world.floodDays[t].toInt() == 0

/** Whether unfinished work of anyone stands on [t]. */
internal fun hasJob(s: SimState, t: TileIndex): Boolean {
    for (i in s.jobs.indices) if (s.jobs[i].tile == t) return true
    return false
}

internal fun isSite(s: SimState, t: TileIndex, type: SiteType): Boolean = s.world.siteType[t].toInt() == type.ordinal

/** The level of a site that work of effect [e] makes (spec 4.9). */
internal fun levelOf(e: Float): Int = StrictMath.round(e).coerceIn(0, 10)

internal fun makeSite(s: SimState, t: TileIndex, type: SiteType, level: Int) {
    s.world.siteType[t] = type.ordinal.toByte()
    s.world.siteLevel[t] = level.toByte()
    s.world.siteCondition[t] = 100
    s.world.tended[t] = 0
}

/** [value] as a whole number, rounded up with the chance of its fraction. */
internal fun byChance(rng: Rng, value: Float): Int {
    val whole = value.toInt()
    return if (rng.chance(value - whole)) whole + 1 else whole
}

/** The nearest tile to [centre] that [fits], from 1 to [most] tiles away, the straightest of equals. -1 for none. */
internal inline fun nearestTile(side: Int, centre: TileIndex, most: Int, fits: (TileIndex) -> Boolean): TileIndex {
    val x = centre % side
    val y = centre / side
    for (ring in 1..most) {
        var best = -1
        var off = Int.MAX_VALUE
        for (ny in maxOf(0, y - ring)..minOf(side - 1, y + ring)) {
            // Only the two ends of the rows between the top and the bottom are on the ring
            val step = if (ny == y - ring || ny == y + ring) 1 else 2 * ring
            var nx = x - ring
            while (nx <= x + ring) {
                val aside = StrictMath.abs(nx - x) + StrictMath.abs(ny - y)
                if (nx >= 0 && nx < side && aside < off && fits(ny * side + nx)) {
                    best = ny * side + nx
                    off = aside
                }
                nx += step
            }
        }
        if (best >= 0) return best
    }
    return -1
}

internal fun blocksAcross(side: Int): Int = (side + Limits.BLOCK - 1) / Limits.BLOCK
