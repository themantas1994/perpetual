package game.perpetual.core.world

import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What happens to ground, air, water bodies and sites day by day. */
class LandAirTest {
    private fun state(patch: SimState.() -> Unit = {}) = makeState {
        tick = 1
        patch()
    }

    private fun SimState.moistureAt(x: Int, y: Int) = world.moisture[tile(x, y)].toInt()

    /** Day 80 of a year, when there is no season, so rows 0 and 1 are below warmth 7. */
    private fun spring(patch: SimState.() -> Unit = {}) = state {
        tick = 80
        patch()
    }

    @Test
    fun `moisture moves to 9 times the rain, at most 15 every 10 days`() {
        val s = spring()
        val ctx = makeContext(state = s)
        s.pass(10, ctx)
        assertEquals(15, s.moistureAt(8, 0))
        s.pass(30, ctx)
        assertEquals(45, s.moistureAt(8, 0))
        s.pass(20, ctx)
        assertEquals(45, s.moistureAt(8, 0))
    }

    @Test
    fun `each row is worked out every 10 days`() {
        val s = spring()
        s.pass(1, makeContext(state = s))
        for (y in 0 until 16) assertEquals(if (y == 0 || y == 10) 15 else 0, s.moistureAt(12, y), "row $y at day 80")
    }

    @Test
    fun `fresh water within 3 and a channel add to the moisture`() {
        val s = spring {
            setAir { copy(warmth = 5f) }
            flow(addBody(WaterKind.LAKE, salt = 3f), tile(0, 0))
            flow(addBody(WaterKind.SEA, salt = 8f), tile(15, 0))
            build(SiteType.CHANNEL, tile(8, 0))
        }
        s.pass(60, makeContext(state = s))
        assertEquals(75, s.moistureAt(3, 0))
        assertEquals(45, s.moistureAt(4, 0))
        assertEquals(75, s.moistureAt(1, 3))
        assertEquals(45, s.moistureAt(12, 0), "salt water does not water")
        assertEquals(70, s.moistureAt(8, 0))
        assertEquals(0, s.moistureAt(0, 0), "the water itself")
    }

    @Test
    fun `warmth above 7 dries the ground, and drought cuts the rain to 0,4`() {
        val hot = spring { setAir { copy(warmth = 10f) } }
        hot.pass(60, makeContext(state = hot))
        assertEquals(21, hot.moistureAt(8, 7), "warmth 10 all year on row 7, in the north")

        val dry = spring { world.droughtDaysLeft = 100 }
        dry.pass(20, makeContext(state = dry))
        assertEquals(18, dry.moistureAt(8, 0))
    }

    @Test
    fun `the air drifts to its base by one ten thousandth of the difference a day`() {
        val s = state()
        s.world.air = s.world.air.copy(oxygen = 5f, poison = 10f, warmth = 8.5f, rain = 3f, carbonDioxide = 6f)
        s.pass(1, makeContext(state = s))
        val air = s.world.air
        assertEquals(5.0002f, air.oxygen, 0.00001f)
        assertEquals(9.999f, air.poison, 0.00001f)
        assertEquals(8.4998f, air.warmth, 0.00001f)
        assertEquals(3.0002f, air.rain, 0.00001f)
        assertEquals(5.9998f, air.carbonDioxide, 0.00001f)
    }

    @Test
    fun `power fades by 1 a day`() {
        val s = state()
        s.world.powered[5] = 30
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        assertEquals(29, s.world.powered[5].toInt())
        s.pass(40, ctx)
        assertEquals(0, s.world.powered[5].toInt())
    }

    @Test
    fun `taint fades by 1 in 100 every 30 days`() {
        val s = state()
        s.world.taint.fill(100, 0, 128)
        s.world.taint.fill(50, 128, 256)
        s.pass(30, makeContext(state = s))
        assertTrue((0 until 128).all { s.world.taint[it].toInt() == 99 })
        val low = (128 until 256).map { s.world.taint[it].toInt() }
        assertEquals(setOf(49, 50), low.toSet())
        assertTrue(low.count { it == 49 } in 40..90, "half of 50 is rounded by chance")
    }

    @Test
    fun `held values are put back at the end of the day, but not on water`() {
        val s = spring()
        val t = s.tile(8, 0)
        val other = s.tile(9, 0)
        val wet = s.tile(10, 0)
        s.flow(s.addBody(), wet)
        s.world.holds += TileHold(t, moisture = 90, fatigue = 40, taint = 100)
        s.world.holds += TileHold(other, moisture = null, fatigue = 7, taint = null)
        s.world.holds += TileHold(wet, moisture = 90, fatigue = 40, taint = 30)
        val ctx = makeContext(state = s)
        s.pass(30, ctx) {
            assertEquals(90, s.moistureAt(8, 0))
            assertEquals(40, s.world.fatigue[t].toInt())
            assertEquals(100, s.world.taint[t].toInt())
        }
        assertEquals(7, s.world.fatigue[other].toInt())
        assertNotEquals(90, s.moistureAt(9, 0))
        assertEquals(0, s.moistureAt(10, 0))
        assertEquals(0, s.world.fatigue[wet].toInt())
        assertEquals(0, s.world.taint[wet].toInt())
    }

    @Test
    fun `a body without tiles for a day is deleted, but not before it has had one`() {
        val s = state()
        val filled = s.addBody()
        val unused = s.addBody()
        s.flow(filled, 0, 1)
        val ctx = makeContext(state = s)
        s.pass(3, ctx)
        assertEquals(0, filled.emptyDays)
        assertEquals(-1, unused.emptyDays)
        s.world.water.fill(0)
        s.pass(1, ctx)
        assertNull(s.world.body(filled.id))
        assertNotNull(s.world.body(unused.id))
    }

    @Test
    fun `acid above 3 wears stone and metal sites beside the water`() {
        fun conditions(acid: Float): List<Int> {
            val s = state { setAir { copy(rain = 0f) } }
            val river = s.addBody(acid = acid)
            s.flow(river, s.tile(5, 5), s.tile(12, 5))
            val sites = listOf(
                SiteType.STONE_HOUSE to s.tile(6, 6),
                SiteType.BRIDGE to s.tile(12, 5),
                SiteType.WALL to s.tile(4, 5),
                SiteType.HUT to s.tile(5, 6),
                SiteType.STONE_HOUSE to s.tile(7, 5),
            )
            for ((type, t) in sites) s.build(type, t)
            s.pass(100, makeContext(state = s))
            return sites.map { s.world.siteCondition[it.second].toInt() }
        }
        val strong = conditions(acid = 10f)
        for (i in 0..2) assertTrue(strong[i] in 35..65, "about 50, not ${strong[i]}")
        assertEquals(listOf(100, 100), strong.drop(3), "a hut, and a house 2 tiles away")
        assertEquals(listOf(100, 100, 100, 100, 100), conditions(acid = 3f))
    }

    private class CountingIndex(private val inner: ResourceIndex) : ResourceIndex by inner {
        val rebuilt = ArrayList<Int>()

        override fun rebuild(state: SimState) {
            rebuilt += state.tick
        }

        override fun distance(tag: ResourceTag, tile: TileIndex): Int = 255
    }

    @Test
    fun `the resources are worked out again every 30 days`() {
        val s = state()
        val fake = makeContext(state = s)
        val index = CountingIndex(fake.resources)
        val ctx = object : SimContext by fake {
            override val resources: ResourceIndex = index
        }
        val system = EnvironmentSystem()
        while (s.tick < 100) {
            system.update(s, ctx)
            s.tick++
        }
        assertEquals(listOf(30, 60, 90), index.rebuilt)
    }

    /** A world with a bit of everything that changes on its own. */
    private fun busy(): SimState = makeState(32) {
        setAir { copy(rain = 10f) }
        val peat = addMaterial(fuel = 5f, poison = 1f)
        for (t in 0 until world.tiles step 3) paint(peat, t)
        flowRow(addBody(WaterKind.RIVER, acid = 8f), 10)
        flowRow(addBody(WaterKind.LAKE), 20)
        val tree = addPlant(woody = 9f)
        for (t in 0 until world.tiles step 5) grow(tree, t, 60)
        for (t in 0 until world.tiles step 7) build(SiteType.STONE_HOUSE, t)
        world.taint.fill(33)
    }

    @Test
    fun `the same seed gives the same world, another seed another`() {
        fun after(seed: Long): Long {
            val s = busy()
            s.pass(400, makeContext(seed, s))
            return stateHash(s)
        }
        assertEquals(after(1), after(1))
        assertNotEquals(after(1), after(2))
    }

    @Test
    fun `a system made anew goes on as the one before would have`() {
        val straight = busy()
        val ctx = makeContext(4, straight)
        straight.pass(200, ctx)
        val broken = busy()
        val again = makeContext(4, broken)
        broken.pass(100, again)
        broken.pass(100, again, EnvironmentSystem())
        assertEquals(stateHash(straight), stateHash(broken))
    }
}
