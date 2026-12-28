package game.perpetual.core.world

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GenerateWorldTest {
    private fun spec(seed: Long = 7, side: Int = 128, seaLevel: Float = 0.45f, richness: Float = 1f, blank: Boolean = false) =
        WorldSpec(seed, side, seaLevel, 2f, richness, defaultAir, 0, 0, blank)

    private fun world(spec: WorldSpec) = generateWorld(spec, fixtureTree)

    private fun SimState.body(tile: Int) = world.water[tile].toInt() and 0xFF

    @Test
    fun `T-WLD-1 the same spec gives the same world`() {
        for (side in listOf(128, 192, 256)) {
            assertEquals(stateHash(world(spec(side = side))), stateHash(world(spec(side = side))), "side $side")
        }
        assertNotEquals(stateHash(world(spec(seed = 1))), stateHash(world(spec(seed = 2))))
    }

    @Test
    fun `T-WLD-1 other sizes are refused`() {
        for (side in listOf(0, 16, 64, 127, 129, 191, 255, 257, 512)) {
            assertThrows(IllegalArgumentException::class.java, { world(spec(side = side)) }, "side $side")
        }
    }

    @Test
    fun `settings outside their range are refused`() {
        val bad = listOf(
            spec(seaLevel = -0.1f),
            spec(seaLevel = 1.1f),
            spec(seaLevel = Float.NaN),
            spec(richness = -1f),
            spec(richness = 3.1f),
            spec().copy(latitude = 4.5f),
            spec().copy(air = defaultAir.copy(oxygen = 11f)),
        )
        for (s in bad) assertThrows(IllegalArgumentException::class.java, { world(s) }, "$s")
    }

    @Test
    fun `a blank world is all loam, without water or special rock`() {
        val s = world(spec(blank = true))
        assertTrue(s.world.material.all { it == 0.toByte() })
        assertTrue(s.world.water.all { it == 0.toByte() })
        assertTrue(s.world.bodies.isEmpty())
        assertEquals(24, s.world.materials.size)
    }

    @Test
    fun `the world takes its latitude and air from the spec, and time has not begun`() {
        val air = defaultAir.copy(oxygen = 4f)
        val s = world(spec().copy(latitude = 3f, air = air))
        assertEquals(3f, s.world.latitude)
        assertEquals(air, s.world.air)
        assertEquals(air, s.world.airBase)
        assertEquals(0, s.tick)
    }

    @Test
    fun `the sea level sets how much of the map is water`() {
        val dry = world(spec(seaLevel = 0f))
        assertTrue(dry.world.bodies.none { it.kind == WaterKind.SEA })
        for (level in listOf(0.3f, 0.45f, 0.7f)) {
            val s = world(spec(seaLevel = level))
            val share = s.world.water.count { it != 0.toByte() }.toFloat() / s.world.tiles
            // Rivers add a little to the share of the sea
            assertTrue(share >= level - 0.02f && share <= level + 0.1f, "sea level $level gave $share")
        }
        val drowned = world(spec(seaLevel = 1f))
        assertTrue(drowned.world.water.all { it != 0.toByte() })
    }

    @Test
    fun `every water tile belongs to a body, and every body to a tile`() {
        for (side in listOf(128, 256)) {
            for (seed in 1L..10L) {
                val s = world(spec(seed, side, seaLevel = 0.45f))
                val ids = s.world.bodies.map { it.id }
                assertTrue(ids.size <= Limits.MAX_WATER_BODIES, "$ids")
                assertEquals(ids.sorted().distinct(), ids)
                assertTrue(ids.all { it in 1..200 })
                val used = (0 until s.world.tiles).map { s.body(it) }.filter { it != 0 }.toSet()
                assertEquals(ids.toSet(), used, "side $side seed $seed")
                assertTrue(s.world.bodies.all { it.emptyDays == 0 })
            }
        }
    }

    @Test
    fun `a default world has a sea and rivers with the default chemistry`() {
        val s = world(spec(side = 192))
        val kinds = s.world.bodies.map { it.kind }.toSet()
        assertTrue(WaterKind.SEA in kinds && WaterKind.RIVER in kinds, "$kinds")
        for (b in s.world.bodies) {
            val values = listOf(b.salt, b.poison, b.acid, b.nourishment)
            val expected = when (b.kind) {
                WaterKind.RIVER -> listOf(0f, 0f, 1f, 5f)
                WaterKind.LAKE -> listOf(0f, 0f, 1f, 6f)
                WaterKind.SEA -> listOf(8f, 0f, 1f, 6f)
            }
            assertEquals(expected, values, b.name)
        }
        assertEquals(s.world.bodies.size, s.world.bodies.map { it.name }.toSet().size)
    }

    @Test
    fun `richness decides only the special rock, each step having its own luck`() {
        val none = world(spec(richness = 0f))
        val some = world(spec(richness = 1f))
        val much = world(spec(richness = 3f))
        fun special(s: SimState) = s.world.material.count { it >= 9 }
        assertEquals(0, special(none))
        assertTrue(special(some) > 0)
        assertTrue(special(much) > special(some))
        assertArrayEquals(none.world.water, much.world.water)
        for (t in 0 until none.world.tiles) {
            if (much.world.material[t] < 9) assertEquals(none.world.material[t], much.world.material[t])
        }
    }

    @Test
    fun `a world starts with no life, no sites and no weather`() {
        val s = world(spec())
        assertTrue(s.plantSpecies.isEmpty() && s.animalSpecies.isEmpty())
        assertEquals(0, s.humans.count)
        assertEquals(0, s.animals.count)
        for (a in listOf(s.world.mined, s.world.fireDays, s.world.floodDays, s.world.siteType, s.plants)) {
            assertTrue(
                a.all {
                    it ==
                        0.toByte()
                },
            )
        }
    }
}
