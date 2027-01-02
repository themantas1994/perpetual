package game.perpetual.core.humans

import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaceFoundersTest {
    private fun world(founders: Int, perpetuals: Int): SimState {
        val base = makeState(32)
        val spec = WorldSpec(1, 32, 0.45f, 2f, 1f, base.spec.air, founders, perpetuals, blank = true)
        return SimState(spec, fixtureTree).apply {
            world.materials += base.world.materials[0]
            world.bodies += WaterBody(1, "Lake", WaterKind.LAKE, 0f, 0f, 1f, 5f)
            plantSpecies += PlantSpecies(0, "Berry", 0, 0.1f, 0f, 0f, 5f, 0f, Habitat.LAND, FloatArray(5), alive = true)
        }
    }

    /** Where the founders stand, on a world with water at [water] and berries around [berries]. */
    private fun place(s: SimState, water: List<Int>, berries: List<Int>, calls: TestCalls = TestCalls()): List<Int> {
        for (t in water) s.world.water[t] = 1
        for (t in berries) s.plants[t * 24] = 80
        val index = DistanceResourceIndex()
        index.rebuild(s)
        val ctx = object : SimContext by makeContext(1, s) {
            override val resources = index
        }
        placeFounders(s, ctx, calls)
        assertTrue(s.events.isEmpty())
        return (0 until s.humans.count).map { s.humans.tile[it] }
    }

    @Test
    fun `founders stand together by fresh water and food, adults of both sexes`() {
        val s = world(30, 2)
        val calls = TestCalls()
        val water = 20 * 32 + 20
        // One patch of berries is far from water, the other beside it
        val tiles = place(s, listOf(water), listOf(2 * 32 + 2, water + 2), calls)
        assertEquals(30, tiles.size)
        val tile = tiles.distinct().single()
        assertTrue(maxOf(kotlin.math.abs(tile % 32 - 20), kotlin.math.abs(tile / 32 - 20)) <= 3) { "tile $tile" }
        assertEquals(0, s.world.water[tile].toInt())
        val h = s.humans
        assertEquals(15, (0 until h.count).count { h.sex[it].toInt() == Sex.F.ordinal })
        for (i in 0 until h.count) {
            assertTrue((s.tick - h.bornTick[i]) / 365 in 18..35)
            assertEquals(-1, h.mother[i])
            assertEquals(3f, h.tolerance[i * 5 + Tol.OXYGEN_MIN.ordinal])
        }
        assertEquals(2, calls.souls.size)
        assertEquals(2, (0 until h.count).count { h.soul[it] >= 0 })
        assertEquals(0, s.unborn)
    }

    @Test
    fun `founders get the land with the most places to live, not the best tile on a small one`() {
        val s = world(1, 0)
        // A river from top to bottom cuts off a strip with the richest spot of all
        val river = List(32) { it * 32 + 8 }
        val rich = List(9) { (4 + it / 3) * 32 + 3 + it % 3 }
        val poor = List(30) { it * 32 + 11 }
        val tile = place(s, river, rich + poor).single()
        assertTrue(tile % 32 > 8) { "tile $tile" }
    }

    @Test
    fun `poisoned land is passed by`() {
        val s = world(1, 0)
        val water = 20 * 32 + 20
        // Food and water, but poisoned, against food and water, clean
        val poisoned = water + 1
        val clean = 5 * 32 + 5
        s.world.water[clean + 1] = 1
        s.world.taint[poisoned] = 100
        for (dy in -4..4) {
            for (dx in -4..4) s.world.taint[water + dy * 32 + dx] = 100
        }
        val tile = place(s, listOf(water), listOf(poisoned, clean)).single()
        assertTrue(maxOf(kotlin.math.abs(tile % 32 - 6), kotlin.math.abs(tile / 32 - 5)) <= 4) { "tile $tile" }
        assertEquals(0, s.world.taint[tile].toInt())
    }

    @Test
    fun `no founders where there is no land, and none when none are asked for`() {
        val sea = world(5, 1)
        assertTrue(place(sea, List(32 * 32) { it }, emptyList()).isEmpty())
        assertTrue(place(world(0, 0), listOf(5), listOf(7)).isEmpty())
    }
}
