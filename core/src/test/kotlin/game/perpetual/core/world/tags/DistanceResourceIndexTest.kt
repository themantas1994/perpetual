package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DistanceResourceIndexTest {
    private fun DistanceResourceIndex.all(s: SimState) =
        IntArray(32 * s.world.tiles) { distance(ResourceTag.entries[it / s.world.tiles], it % s.world.tiles) }

    /** The distances that a search of every pair of tiles gives from [SimState.supply]. */
    private fun bruteForce(s: SimState): IntArray {
        val side = s.world.side
        val tiles = s.world.tiles
        val result = IntArray(32 * tiles) { 255 }
        for (tag in 0 until 32) {
            val sources = (0 until tiles).filter { s.supply[it] and (1 shl tag) != 0 }
            for (t in 0 until tiles) {
                var best = 255
                for (source in sources) {
                    val dx = StrictMath.abs(t % side - source % side)
                    val dy = StrictMath.abs(t / side - source / side)
                    best = minOf(best, maxOf(dx, dy))
                }
                result[tag * tiles + t] = best
            }
        }
        return result
    }

    private fun Rng.value() = int(101) / 10f

    /** A few of everything, scattered. With [sparse] almost nothing, so that distances are long. */
    private fun randomState(seed: Long): SimState {
        val rng = createRng(seed, Stream.WORLD_GEN)
        val sparse = seed % 2 == 0L
        val s = barrenState(24) {
            setAir { copy(oxygen = if (seed % 7 == 0L) 4f else 7f, rain = rng.value()) }
        }
        fun anyTile() = rng.int(s.world.tiles)
        fun some(many: Int) = if (sparse) rng.int(2) else rng.int(many)
        repeat(some(40)) {
            val deposits = Array(2) { Deposit.entries[rng.int(12)] to rng.value() }
            val material = s.addMaterial(rng.value(), rng.value(), rng.value(), rng.value(), rng.value(), *deposits)
            s.paint(material, anyTile())
        }
        repeat(some(6)) {
            val body = s.addBody(WaterKind.entries[rng.int(3)], rng.value(), rng.value() / 3, rng.value() / 2, rng.value())
            s.flow(body, anyTile(), anyTile())
        }
        repeat(some(5)) {
            val plant = s.addPlant(rng.value(), rng.value(), rng.value(), rng.value())
            s.grow(plant, anyTile(), rng.int(101))
        }
        repeat(some(5)) {
            val habitat = if (rng.chance(0.4f)) Habitat.WATER else Habitat.LAND
            val species = s.addAnimalSpecies(rng.value(), rng.value(), habitat)
            val wet = (0 until s.world.tiles).filter { s.world.water[it] != 0.toByte() }
            val at = if (habitat == Habitat.WATER && wet.isNotEmpty()) wet[rng.int(wet.size)] else anyTile()
            s.addAnimal(species, at)
        }
        repeat(some(4)) { s.build(if (rng.chance(0.5f)) SiteType.WELL else SiteType.POWER_WORKS, anyTile()) }
        for (t in 0 until s.world.tiles) {
            s.world.moisture[t] = rng.int(101).toByte()
            s.world.powered[t] = rng.int(2).toByte()
        }
        repeat(some(3)) {
            val stock = s.addSettlement(anyTile()).stock
            repeat(3) { stock[rng.int(stock.size)] = 5f }
        }
        return s
    }

    @Test
    fun `distances equal a search of every tile, for every tag, on 100 random maps`() {
        val index = DistanceResourceIndex()
        var seen = 0
        for (seed in 1L..100L) {
            val s = randomState(seed)
            index.rebuild(s)
            for (t in 0 until s.world.tiles) seen = seen or s.supply[t]
            assertArrayEquals(bruteForce(s), index.all(s), "seed $seed")
        }
        assertEquals(-1, seen, "every tag was on some map")
    }

    @Test
    fun `a distance can be 255, the whole side of the largest map`() {
        val s = barrenState(256) { paint(addMaterial(hardness = 5f, fertility = 3f), 0) }
        val index = DistanceResourceIndex()
        index.rebuild(s)
        assertEquals(0, index.distance(ResourceTag.STONE, 0))
        assertEquals(254, index.distance(ResourceTag.STONE, s.tile(100, 254)))
        assertEquals(255, index.distance(ResourceTag.STONE, s.tile(255, 255)))
        assertTrue(index.mask(s.tile(255, 255), 255) and (1 shl ResourceTag.STONE.ordinal) != 0)
        assertFalse(index.mask(s.tile(255, 255), 254) and (1 shl ResourceTag.STONE.ordinal) != 0)
    }

    @Test
    fun `coal does not bring copper`() {
        val s = barrenState { paint(addMaterial(3f, 1f, 0f, 0f, 6f, Deposit.COAL to 8f), 100) }
        val index = DistanceResourceIndex()
        index.rebuild(s)
        assertEquals(0, index.distance(ResourceTag.COAL, 100))
        for (t in 0 until s.world.tiles) {
            assertEquals(255, index.distance(ResourceTag.COPPER, t))
            assertFalse(index.mask(t, 1000) and (1 shl ResourceTag.COPPER.ordinal) != 0, "not within any reach")
        }
    }

    @Test
    fun `the mask holds the tags within reach`() {
        val s = barrenState {
            paint(addMaterial(hardness = 5f, fertility = 3f), tile(0, 0))
            flow(addBody(WaterKind.SEA, salt = 8f, nourishment = 0f), tile(10, 10))
        }
        val index = DistanceResourceIndex()
        index.rebuild(s)
        val stone = tagBit(ResourceTag.STONE)
        val sea = tagBit(ResourceTag.WATER) or tagBit(ResourceTag.SALT_WATER)
        assertEquals(0, index.mask(s.tile(5, 5), 4))
        assertEquals(stone or sea, index.mask(s.tile(5, 5), 5))
        assertEquals(sea, index.mask(s.tile(9, 9), 5))
    }

    private fun tagBit(tag: ResourceTag) = 1 shl tag.ordinal

    @Test
    fun `painting is picked up within 10 tiles of the stroke, at once`() {
        val s = barrenState(64)
        val index = DistanceResourceIndex()
        index.rebuild(s)
        val stone = s.addMaterial(hardness = 5f, fertility = 3f)
        val stroke: TileIndex = s.tile(20, 20)
        s.paint(stone, s.tile(30, 30), s.tile(31, 20))
        index.rebuildNear(s, intArrayOf(stroke))
        assertEquals(0, index.distance(ResourceTag.STONE, s.tile(30, 30)))
        assertEquals(10, index.distance(ResourceTag.STONE, stroke))
        assertEquals(29, index.distance(ResourceTag.STONE, s.tile(59, 30)), "distances are right over the whole map")
        assertEquals(11, index.distance(ResourceTag.STONE, s.tile(31, 19)), "11 tiles away waits for the next full look")
        assertEquals(0, s.supply[s.tile(31, 20)])
        s.paint(0, s.tile(30, 30))
        index.rebuildNear(s, intArrayOf(stroke))
        assertEquals(255, index.distance(ResourceTag.STONE, stroke))
    }

    @Test
    fun `an index that has been used works out what a new one would`() {
        val used = DistanceResourceIndex()
        for (seed in 1L..30L) {
            val s = randomState(seed)
            used.rebuild(s)
            val fresh = DistanceResourceIndex()
            fresh.restore(s)
            assertArrayEquals(fresh.all(s), used.all(s), "seed $seed")
        }
        val small = barrenState(16) { paint(addMaterial(hardness = 5f, fertility = 3f), 7) }
        used.rebuild(small)
        assertArrayEquals(bruteForce(small), used.all(small))
    }

    @Test
    fun `restore takes the supply as saved, not the world as it is now`() {
        val s = randomState(1)
        val index = DistanceResourceIndex()
        index.rebuild(s)
        val saved = index.all(s)
        val supply = s.supply.copyOf()
        s.world.material.fill(0)
        s.world.water.fill(0)
        s.plants.fill(0)
        val loaded = DistanceResourceIndex()
        loaded.restore(s)
        assertArrayEquals(saved, loaded.all(s))
        assertArrayEquals(supply, s.supply)
    }

    @Test
    fun `asking does not change the state`() {
        val s = randomState(3)
        val index = DistanceResourceIndex()
        index.rebuild(s)
        val supply = s.supply.copyOf()
        index.mask(5, 10)
        index.distance(ResourceTag.WOOD, 5)
        assertArrayEquals(supply, s.supply)
    }
}
