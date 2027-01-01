package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * Where on the map there is something to fetch from further off than a day's walk: the supply of each block of 8 x 8 tiles, put
 * together once a day when first asked for, without the homes of settlements, whose tags come from their stores.
 */
internal class FarSupply(private val tally: Tally) {
    var stamp = 0
        private set
    var blocks = IntArray(0)
        private set
    var homes = IntArray(0)
        private set

    /** The supply of all blocks together: a tag that is not in it is nowhere. */
    var anywhere = 0
        private set

    fun read(s: SimState) {
        if (stamp == tally.stamp) return
        stamp = tally.stamp
        val side = s.world.side
        val across = across(side)
        if (blocks.size < across * across) blocks = IntArray(across * across)
        if (homes.size < s.world.tiles) homes = IntArray(s.world.tiles)
        for (g in 0 until s.settlements.size) homes[s.settlements[g].home] = stamp
        blocks.fill(0)
        var all = 0
        for (t in 0 until s.world.tiles) {
            if (homes[t] != stamp) {
                val b = t / side / Limits.BLOCK * across + t % side / Limits.BLOCK
                blocks[b] = blocks[b] or s.supply[t]
                all = all or s.supply[t]
            }
        }
        anywhere = all
    }

    fun across(side: Int): Int = (side + Limits.BLOCK - 1) / Limits.BLOCK

    /**
     * A tile with [tag] within [reach] of [home] that [has] what is wanted: blocks are searched outwards from that of home, and at
     * most [LifeModeRates.FAR_TRIES] tiles are looked at. -1 for none.
     */
    inline fun find(s: SimState, home: TileIndex, reach: Int, tag: ResourceTag, has: (TileIndex) -> Boolean): TileIndex {
        read(s)
        val side = s.world.side
        val across = across(side)
        val x = home % side / Limits.BLOCK
        val y = home / side / Limits.BLOCK
        var tries = 0
        val bit = 1 shl tag.ordinal
        if (anywhere and bit == 0) return -1
        for (ring in 0 until across) {
            // The nearest tile of a block this many blocks off
            if (ring > 0 && (ring - 1) * Limits.BLOCK + 1 > reach) break
            for (by in maxOf(0, y - ring)..minOf(across - 1, y + ring)) {
                val step = if (by == y - ring || by == y + ring) 1 else maxOf(1, 2 * ring)
                var bx = x - ring
                while (bx <= x + ring) {
                    if (bx in 0 until across && blocks[by * across + bx] and bit != 0) {
                        for (ty in by * Limits.BLOCK until minOf(side, (by + 1) * Limits.BLOCK)) {
                            for (tx in bx * Limits.BLOCK until minOf(side, (bx + 1) * Limits.BLOCK)) {
                                val t = ty * side + tx
                                if (s.supply[t] and bit == 0 || homes[t] == stamp || tilesBetween(side, home, t) > reach) continue
                                if (has(t)) return t
                                if (++tries == LifeModeRates.FAR_TRIES) return -1
                            }
                        }
                    }
                    bx += step
                }
            }
        }
        return -1
    }
}
