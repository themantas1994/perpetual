package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.engine.createRng
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flow
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The ways that a crowd shares, against a search of the simplest kind. */
class WaysToTest {
    private val side = 40
    private val rng = createRng(9, Stream.WORLD_GEN)

    private fun isOpen(s: SimState, t: TileIndex): Boolean =
        (s.world.water[t].toInt() == 0 || s.world.siteType[t].toInt() == SiteType.BRIDGE.ordinal) &&
            s.world.fireDays[t].toInt() == 0 &&
            s.world.floodDays[t].toInt() == 0

    /** The open neighbours of [t]; nobody squeezes between two closed tiles that touch at a corner. */
    private fun steps(s: SimState, t: TileIndex): List<TileIndex> {
        val x = t % side
        val y = t / side
        val next = ArrayList<TileIndex>()
        for (ny in y - 1..y + 1) {
            for (nx in x - 1..x + 1) {
                if (nx !in 0 until side || ny !in 0 until side || (nx == x && ny == y) || !isOpen(s, ny * side + nx)) continue
                if (nx == x || ny == y || isOpen(s, y * side + nx) || isOpen(s, ny * side + x)) next += ny * side + nx
            }
        }
        return next
    }

    /** The steps from [from] to within [close] of [target], 0 if there is no way of at most [most]. */
    private fun plain(s: SimState, from: TileIndex, target: TileIndex, close: Int, most: Int): Int {
        var ring = listOf(from)
        val met = hashSetOf(from)
        for (count in 1..most) {
            ring = ring.flatMap { steps(s, it) }.filter { met.add(it) }
            if (ring.any { distance(side, it, target) <= close }) return count
        }
        return 0
    }

    /** Water, bridges, fire and flood here and there, and walls of water with gaps. Only some tiles change from one map to the next. */
    private fun change(s: SimState, tiles: Int) {
        val river = s.world.bodies.first()
        repeat(tiles) {
            val t = rng.int(s.world.tiles)
            s.world.water[t] = 0
            s.world.siteType[t] = 0
            s.world.fireDays[t] = 0
            s.world.floodDays[t] = 0
            when (rng.int(12)) {
                0, 1, 2 -> s.flow(river, t)

                3 -> s.world.siteType[t] = SiteType.BRIDGE.ordinal.toByte()

                4 -> {
                    s.flow(river, t)
                    s.world.siteType[t] = SiteType.BRIDGE.ordinal.toByte()
                }

                5 -> s.world.fireDays[t] = 2

                6 -> s.world.floodDays[t] = 2
            }
        }
        if (rng.chance(0.3f)) {
            val x = rng.int(side)
            val gap = rng.int(side)
            for (y in 0 until side) if (y != gap) s.flow(river, y * side + x)
        }
    }

    @Test
    fun `the same number of steps as a plain search, on 200 maps that change from day to day`() {
        val s = peopleState(side)
        s.addBody()
        val mended = StepMap()
        val ways = WaysTo(BehaviourRates.DETOUR, kept = 4)
        val route = IntArray(BehaviourRates.DETOUR + 1)
        change(s, 900)
        var found = 0
        var none = 0
        repeat(200) { map ->
            // Mostly a few tiles, now and then much of the map
            change(s, if (map % 25 == 24) 500 else rng.int(40))
            mended.beginDay(s)
            val fresh = StepMap().also { it.beginDay(s) }
            assertArrayEquals(fresh.masks, mended.masks, "map $map")
            ways.beginDay(side, mended)
            repeat(6) {
                val target = rng.int(s.world.tiles)
                val within = if (rng.chance(0.5f)) 0 else BehaviourRates.FORAGE_RANGE
                val close = if (within == 0 && !isOpen(s, target)) 1 else within
                // Several for one place, who take up its search where the last one left it
                repeat(8) {
                    val x = (target % side + rng.int(31) - 15).coerceIn(0, side - 1)
                    val y = (target / side + rng.int(31) - 15).coerceIn(0, side - 1)
                    val from = y * side + x
                    val most = 1 + rng.int(BehaviourRates.DETOUR)
                    if (distance(side, from, target) <= close) return@repeat
                    val expected = plain(s, from, target, close, most)
                    val count = ways.find(from, target, within, most, route)
                    assertEquals(expected, count, "map $map: from $x,$y to ${target % side},${target / side} within $within of $most")
                    if (count == 0) {
                        none++
                        return@repeat
                    }
                    found++
                    var here = from
                    for (i in 0 until count) {
                        assertTrue(route[i] in steps(s, here), "map $map: no step from $here to ${route[i]}")
                        here = route[i]
                    }
                    assertTrue(distance(side, here, target) <= close)
                }
            }
        }
        assertTrue(found > 2_000 && none > 500, "$found ways and $none without, too few to show anything")
    }
}
