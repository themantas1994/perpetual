package game.perpetual.core.nature

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.world.waterHarm

/**
 * For each tile the water that an animal there drinks: of the bodies within 6 tiles the least salty, and of those the least harmful.
 * It is worked out again only when the water of the map has changed since the last [refresh].
 */
internal class DrinkMap {
    private var water = ByteArray(0)
    private val salts = FloatArray(IDS)
    private val harms = FloatArray(IDS)

    /** By tile the place of its water in [ranked], and [NOTHING] where there is none. */
    private var rank = ByteArray(0)
    private var rows = ByteArray(0)
    private var ranked = IntArray(0)

    /** Salt of the water to drink at [t], more than any animal bears if there is none. */
    fun salt(t: TileIndex): Float = (rank[t].toInt() and 0xFF).let { if (it == NOTHING) NO_WATER else salts[ranked[it]] }

    /** [waterHarm] of the water to drink at [t]. Only where there is some. */
    fun harm(t: TileIndex): Float = harms[ranked[rank[t].toInt() and 0xFF]]

    fun refresh(s: SimState) {
        val world = s.world
        var same = java.util.Arrays.equals(water, world.water)
        for (i in world.bodies.indices) {
            val body = world.bodies[i]
            val harm = waterHarm(body)
            same = same && salts[body.id] == body.salt && harms[body.id] == harm
            salts[body.id] = body.salt
            harms[body.id] = harm
        }
        if (same) return
        if (water.size != world.tiles) {
            water = ByteArray(world.tiles)
            rank = ByteArray(world.tiles)
            rows = ByteArray(world.tiles)
        }
        world.water.copyInto(water)
        ranked = world.bodies.sortedWith(compareBy<WaterBody>({ it.salt }, { waterHarm(it) }, { it.id })).map { it.id }.toIntArray()
        val rankOf = ByteArray(IDS) { NOTHING.toByte() }
        for (i in ranked.indices) rankOf[ranked[i]] = i.toByte()

        // The least rank of a square is the least of its rows' least ranks
        val side = world.side
        for (y in 0 until side) {
            for (x in 0 until side) {
                var least = NOTHING
                for (nx in maxOf(0, x - RANGE)..minOf(side - 1, x + RANGE)) {
                    least = minOf(least, rankOf[water[y * side + nx].toInt() and 0xFF].toInt() and 0xFF)
                }
                rows[y * side + x] = least.toByte()
            }
        }
        for (y in 0 until side) {
            for (x in 0 until side) {
                var least = NOTHING
                for (ny in maxOf(0, y - RANGE)..minOf(side - 1, y + RANGE)) least = minOf(least, rows[ny * side + x].toInt() and 0xFF)
                rank[y * side + x] = least.toByte()
            }
        }
    }

    private companion object {
        const val RANGE = NatureRates.DRINK_RANGE
        const val IDS = 256

        /** More than the greatest place among 200 bodies. */
        const val NOTHING = 255
        const val NO_WATER = 100f
    }
}
