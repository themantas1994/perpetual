package game.perpetual.core.world

import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.World
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class GenerationStepsTest {
    private val rng = createRng(3, Stream.WORLD_GEN)

    private fun emptyWorld(side: Int) = World(side, 2f).apply { materials += loadMaterials() }

    private fun heights(side: Int, height: (x: Int, y: Int) -> Float) = FloatArray(side * side) { height(it % side, it / side) }

    /** Falls to the east, along a valley in row [floor]. */
    private fun valley(side: Int, floor: Int) = heights(side) { x, y -> 1f - x / side.toFloat() + abs(y - floor) / side.toFloat() }

    private fun World.bodyAt(x: Int, y: Int): WaterBody? = body(water[y * side + x].toInt() and 0xFF)

    private fun World.tilesOf(kind: WaterKind) = (0 until tiles).count { body(water[it].toInt() and 0xFF)?.kind == kind }

    @Test
    fun `noise is between 0 and 1 and uses the whole range`() {
        val noise = valueNoise(128, 128 / 3f, 5, rng)
        assertEquals(0f, noise.min())
        assertEquals(1f, noise.max())
        // Neighbouring tiles differ little: this is not white noise
        for (y in 0 until 128) for (x in 1 until 128) assertTrue(abs(noise[y * 128 + x] - noise[y * 128 + x - 1]) < 0.25f)
    }

    @Test
    fun `height falls towards the border`() {
        val side = 128
        val height = heightField(side, rng)
        var middle = 0f
        var border = 0f
        for (i in 0 until side) {
            border += height[i] + height[(side - 1) * side + i]
            middle += height[side / 2 * side + side / 4 + i / 2] * 2
        }
        assertTrue(border < middle)
        assertTrue(height.all { it <= 1f && it >= -0.7f })
    }

    @Test
    fun `a large area at the edge is sea, a small or closed one is a lake`() {
        val side = 64
        val world = emptyWorld(side)
        // The west strip touches the edge and has 320 tiles; a 20 x 20 pond in the middle has 400; a corner pond has 9
        val height = heights(side) { x, y ->
            if (x < 5 || (x in 20..39 && y in 20..39) || (x >= side - 3 && y >= side - 3)) 0f else 0.5f
        }
        fillSeas(world, height, (320 + 400 + 9) / (side * side).toFloat(), 200)
        assertEquals(WaterKind.SEA, world.bodyAt(0, 0)!!.kind)
        assertEquals(WaterKind.LAKE, world.bodyAt(30, 30)!!.kind)
        assertEquals(WaterKind.LAKE, world.bodyAt(side - 1, side - 1)!!.kind)
        assertEquals(3, world.bodies.size)
        assertEquals(320 + 400 + 9, world.water.count { it != 0.toByte() })
    }

    @Test
    fun `when there are more waters than bodies allowed, the largest get them`() {
        val side = 64
        val world = emptyWorld(side)
        // 256 ponds of one tile and one of four
        val height = heights(side) { x, y -> if ((x % 4 == 1 && y % 4 == 1) || (x in 5..6 && y in 1..2)) 0f else 0.5f }
        fillSeas(world, height, 259 / (side * side).toFloat(), 10)
        assertEquals(10, world.bodies.size)
        assertEquals(9 + 4, world.water.count { it != 0.toByte() })
        assertTrue(world.bodyAt(5, 1) != null)
    }

    @Test
    fun `a river runs downhill to the edge`() {
        val side = 64
        val world = emptyWorld(side)
        riverFrom(world, valley(side, 10), 10 * side + 5)
        assertEquals(listOf(WaterKind.RIVER), world.bodies.map { it.kind })
        assertTrue(world.bodyAt(5, 10) != null)
        assertEquals(side - 5, world.tilesOf(WaterKind.RIVER))
    }

    @Test
    fun `a river that joins another takes its body`() {
        val side = 64
        val world = emptyWorld(side)
        val height = valley(side, 30)
        riverFrom(world, height, 30 * side + 5)
        riverFrom(world, height, 10 * side + 5)
        assertEquals(1, world.bodies.size)
        assertEquals(world.bodyAt(5, 30), world.bodyAt(5, 10))
    }

    @Test
    fun `a river that meets the sea ends there`() {
        val side = 64
        val world = emptyWorld(side)
        // The east quarter is sea
        val height = heights(side) { x, y -> if (x >= 48) 0f else 1f - x / side.toFloat() + abs(y - 10) / side.toFloat() }
        fillSeas(world, height, 0.25f, 200)
        riverFrom(world, height, 10 * side + 5)
        assertEquals(setOf(WaterKind.SEA, WaterKind.RIVER), world.bodies.map { it.kind }.toSet())
        assertEquals(side * 3 / 4 - 5, world.tilesOf(WaterKind.RIVER))
    }

    @Test
    fun `a river stuck for 30 steps ends as a lake of 9 tiles`() {
        val side = 64
        val world = emptyWorld(side)
        val height = heights(side) { x, y -> maxOf(abs(x - 32), abs(y - 32)) / side.toFloat() }
        riverFrom(world, height, 32 * side + 25)
        assertEquals(9, world.tilesOf(WaterKind.LAKE))
        // 7 steps down to the lowest point, then 30 more
        assertTrue(world.tilesOf(WaterKind.RIVER) in 1..37, "${world.tilesOf(WaterKind.RIVER)}")
    }

    @Test
    fun `there is a source for every 16 tiles of side, 12 apart and high up`() {
        val side = 128
        val height = heightField(side, rng)
        val world = emptyWorld(side)
        val sources = riverSources(world, height, rng)
        assertEquals(side / 16, sources.size)
        val bar = height.sortedArray()[(side * side * 0.85f).toInt()]
        for (a in sources) {
            assertTrue(height[a] >= bar)
            for (b in sources) if (a != b) assertTrue(maxOf(abs(a % side - b % side), abs(a / side - b / side)) >= 12)
        }
    }

    @Test
    fun `base land follows height and water`() {
        val side = 64
        val world = emptyWorld(side)
        // Sea west of x 8, a lake around (40, 32), then a hill and a mountain in the east
        val height = heights(side) { x, y ->
            when {
                x < 8 -> 0f
                x in 38..42 && y in 20..44 -> 0.2f
                x in 50..55 -> 0.75f
                x >= 56 -> 0.9f
                else -> 0.4f
            }
        }
        fillSeas(world, height, height.count { it <= 0.2f } / (side * side).toFloat(), 200)
        assertEquals(WaterKind.LAKE, world.bodyAt(40, 32)!!.kind)
        baseLand(world, height, rng)
        fun materials(xs: IntRange, ys: IntRange) = ys.flatMap { y -> xs.map { x -> world.material[y * side + x].toInt() } }
        assertTrue(materials(56..63, 0..63).all { it == 7 || it == 8 })
        assertTrue(materials(50..55, 0..63).all { it == 5 || it == 6 })
        assertTrue(materials(8..8, 0..63).all { it == 2 })
        val shore = materials(36..37, 20..44) + materials(43..44, 20..44)
        assertTrue(shore.all { it == 3 || it == 1 || it == 0 })
        assertTrue(shore.toSet().size == 3, "$shore")
        assertTrue(materials(12..34, 0..63).all { it == 0 || it == 4 || it == 2 })
    }

    @Test
    fun `patches of rock number as a Poisson draw`() {
        for (mean in listOf(0f, 1.5f, 6f, 32f)) {
            val draws = IntArray(4_000) { poisson(mean, rng) }
            assertEquals(mean.toDouble(), draws.average(), 0.05 + mean * 0.05)
        }
    }

    @Test
    fun `rock is put on land, high or low by its kind`() {
        val side = 192
        val high = IntArray(24)
        val low = IntArray(24)
        repeat(10) { seed ->
            val world = emptyWorld(side)
            // The north is sea, then low land, then high land
            val height = heights(side) { _, y ->
                if (y < 64) {
                    0f
                } else if (y < 128) {
                    0.3f
                } else {
                    0.6f
                }
            }
            fillSeas(world, height, 1f / 3, 200)
            placeRocks(world, height, 1f, createRng(seed.toLong(), Stream.WORLD_GEN))
            for (t in 0 until world.tiles) {
                val m = world.material[t].toInt()
                if (m < 9) continue
                assertEquals(0, world.water[t].toInt(), "rock under water")
                if (height[t] > 0.5f) high[m]++ else low[m]++
            }
        }
        val lowland = setOf(16, 19, 21, 22)
        for (m in 9..23) {
            val preferred = if (m in lowland) low[m] else high[m]
            val other = if (m in lowland) high[m] else low[m]
            assertTrue(preferred > other * 2, "material $m: $preferred against $other")
        }
    }
}
