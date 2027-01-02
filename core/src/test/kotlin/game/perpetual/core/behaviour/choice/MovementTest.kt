package game.perpetual.core.behaviour

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.engine.createRng
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.grow
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Moving, as spec 4.5 has it. */
class MovementTest {
    /** Someone who is on the way from [from] to [to], with no need of anything. */
    private fun walker(s: SimState, from: TileIndex, to: TileIndex, vararg rules: Pair<Mode, FakeRule>): Village {
        s.tick = 1
        val slot = s.person(from) { trait(it, Trait.CURIOSITY, 0f) }
        s.humans.busy(slot, Purpose.TRAVEL, target = to)
        return Village(s, *rules)
    }

    private fun Village.tile() = s.humans.tile[0]

    @Test
    fun `the way home is found however long it is, and nobody walks to and fro before an obstacle`() {
        // A river from the top of the map almost to the bottom, and the home just across
        val s = peopleState(96)
        val river = s.addBody()
        for (y in 0..90) s.flow(river, s.tile(48, y))
        val town = s.contentTown(s.tile(52, 20))
        val slot = s.person(s.tile(44, 20), town)
        val village = Village(s)
        var left = Int.MAX_VALUE
        repeat(40) {
            s.humans.busy(slot, Purpose.TRAVEL, target = town.home)
            village.days(1) { state -> for (need in Need.entries) state.humans.need(slot, need, 0f) }
            val y = s.humans.tile[slot] / 96
            val now = if (s.humans.tile[slot] % 96 < 48) 2 * 91 - y else y
            assertTrue(now < left || s.humans.tile[slot] == town.home, "turned back on day $it")
            left = now
        }
        assertEquals(town.home, s.humans.tile[slot])
    }

    @Test
    fun `4 tiles a day on foot, also at a slant`() {
        val s = peopleState(64)
        val v = walker(s, s.tile(10, 10), s.tile(30, 15))
        v.days(1)
        assertEquals(s.tile(14, 14), v.tile())
        assertEquals(day(Instinct.MOVE), s.humans.doing[0].toInt())
        v.days(1)
        assertEquals(s.tile(18, 15), v.tile())
        v.days(3)
        assertEquals(s.tile(30, 15), v.tile())
        assertEquals(5, s.humans.did(0, Instinct.MOVE.ordinal))
        assertEquals(5, v.parts.looked.size, "they look around on each new tile")
    }

    @Test
    fun `half as far on ground of hardness 7, twice as far on a road`() {
        val s = peopleState(64)
        s.paint(s.addMaterial(hardness = 7f), *IntArray(64) { s.tile(it, 5) })
        s.paint(s.addMaterial(hardness = 6.9f), *IntArray(64) { s.tile(it, 6) })
        for (x in 0 until 64) s.build(SiteType.ROAD, s.tile(x, 7))
        fun after(y: Int): Int = walker(s, s.tile(1, y), s.tile(60, y)).also { it.days(1) }.s.humans.let { h ->
            (h.tile[h.count - 1] % 64 - 1).also { h.remove(h.count - 1) }
        }
        assertEquals(2, after(5))
        assertEquals(4, after(6))
        assertEquals(8, after(7))
    }

    @Test
    fun `water stops people without a boat, and the target is dropped`() {
        val s = peopleState()
        s.flowRow(s.addBody(), 10)
        val v = walker(s, s.tile(16, 14), s.tile(16, 5))
        v.days(6)
        assertTrue(v.tile() / 32 > 10)
        assertFalse(s.humans.target[0] == s.tile(16, 5) && s.humans.purpose[0].toInt() == Purpose.TRAVEL.ordinal, "still going there")
    }

    @Test
    fun `they find the way round within 24 steps, and no further`() {
        fun crosses(ford: Int): Boolean {
            val s = peopleState(64)
            s.flowRow(s.addBody(), 20)
            s.world.water[s.tile(10 + ford, 20)] = 0
            val v = walker(s, s.tile(10, 22), s.tile(10, 18))
            v.days(30) { h -> h.humans.needs.fill(0f) }
            return s.humans.tile[0] / 64 < 20
        }
        assertTrue(crosses(ford = 1))
        assertTrue(crosses(ford = 9))
        assertFalse(crosses(ford = 40))
    }

    @Test
    fun `nobody slips between two water tiles that touch at a corner`() {
        val s = peopleState()
        val river = s.addBody()
        for (i in 0 until 32) s.flow(river, s.tile(i, i))
        val v = walker(s, s.tile(12, 8), s.tile(8, 12))
        v.days(12) { it.humans.needs.fill(0f) }
        assertTrue(v.tile() % 32 > v.tile() / 32, "still on their own side")
    }

    @Test
    fun `a bridge crosses water`() {
        val s = peopleState()
        s.flowRow(s.addBody(), 10)
        s.build(SiteType.BRIDGE, s.tile(16, 10))
        val v = walker(s, s.tile(16, 12), s.tile(16, 8))
        v.days(1)
        assertEquals(s.tile(16, 8), v.tile())
    }

    @Test
    fun `a boat crosses water that is not too wide, and its action is worked each day on the water`() {
        fun cross(width: Int, range: Int): Village {
            val s = peopleState()
            val sea = s.addBody()
            for (y in 10 until 10 + width) s.flowRow(sea, y)
            val v = walker(s, s.tile(16, 9), s.tile(16, 10 + width), Mode.CROSS_WATER to FakeRule(where = { _, _ -> -1 }))
            s.humans.learnTo(0, "raft")
            val wood = s.addPlant(woody = 9f)
            for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) s.grow(wood, t, 50)
            v.ctx.resources.rebuild(s)
            v.parts.waterSpeed = 2f
            v.parts.waterRange = range
            v.days(8) { it.humans.needs.fill(0f) }
            return v
        }
        val v = cross(width = 6, range = 3)
        assertEquals(16, v.s.humans.tile.first() / 32)
        val worked = v.rule(Mode.CROSS_WATER).worked
        assertEquals("raft", worked.first().action)
        assertEquals(3, worked.size, "6 tiles of water at 2 a day")
        assertEquals(worked.size, v.s.humans.did(0, day("raft")))
        assertEquals(9, cross(width = 7, range = 3).s.humans.tile.first() / 32, "the middle is 4 tiles from land")
    }

    @Test
    fun `whoever can ride goes further, and the ride is worked on days of travel`() {
        val s = peopleState(64)
        val v = walker(s, s.tile(2, 5), s.tile(50, 5), Mode.MOVE_FAST to FakeRule(where = { _, _ -> -1 }))
        s.humans.learnTo(0, "shoe")
        s.world.material[s.tile(60, 60)] = 0
        v.parts.landSpeed = 2.5f
        v.days(1)
        assertEquals(s.tile(12, 5), v.tile())
        val can = canDo(s, 0, action("shoe"), v.ctx)
        assertEquals(if (can) listOf("shoe") else emptyList<String>(), v.rule(Mode.MOVE_FAST).worked.map { it.action })
    }

    @Test
    fun `they do not walk into fire or flood, and leave a tile that has it`() {
        val s = peopleState()
        for (y in 0 until 32) s.world.fireDays[s.tile(12, y)] = 5
        val v = walker(s, s.tile(10, 10), s.tile(14, 10))
        v.days(1)
        assertTrue(v.tile() % 32 < 12)

        val wet = peopleState()
        for (y in 8..12) for (x in 8..12) wet.world.floodDays[wet.tile(x, y)] = 3
        val slot = wet.person(wet.tile(11, 10))
        Village(wet).days(1)
        assertEquals(13, wet.humans.tile[slot] % 32)
        assertEquals(day(Instinct.FLEE), wet.humans.doing[slot].toInt())
        assertEquals(1, wet.humans.did(slot, Instinct.FLEE.ordinal))
    }

    @Test
    fun `someone in the water without a boat swims to land within 3 tiles, or drowns`() {
        val s = peopleState()
        val lake = s.addBody()
        for (y in 0 until 20) s.flowRow(lake, y)
        val near = s.person(s.tile(5, 17))
        val far = s.person(s.tile(5, 16))
        Village(s).days(1)
        assertEquals(20, s.humans.tile[near] / 32)
        assertEquals(0f, s.humans.health[far])
    }

    @Test
    fun `a journey of over 20 tiles from home is an event`() {
        fun journeys(tiles: Int): Int {
            val s = peopleState(64)
            val town = s.town(s.tile(5, 5), food = 1000f)
            val v = walker(s, s.tile(5 + tiles - 4, 5), s.tile(5 + tiles, 5))
            s.humans.settlement[0] = town.id
            v.days(1)
            val events = s.events.filter { it.kind == EventKind.JOURNEY }
            for (e in events) {
                assertEquals(s.humans.id[0], e.actor)
                assertEquals(s.tile(5 + tiles, 5), e.tile)
                assertEquals(s.humans.name[0], e.actorName)
                assertFalse(e.keep)
            }
            return events.size
        }
        assertEquals(1, journeys(21))
        assertEquals(0, journeys(20))
    }

    @Test
    fun `those who are far from home go back when nothing presses`() {
        val s = peopleState(64)
        val town = s.contentTown(s.tile(10, 10))
        s.flow(s.addBody(), s.tile(9, 9))
        val slot = s.person(s.tile(30, 10), town)
        val v = Village(s)
        v.days(6)
        assertTrue(apart(s, s.humans.tile[slot], town.home) <= 5)
        assertEquals(town.id, s.humans.settlement[slot])
    }

    @Test
    fun `whoever is thirsty on the way home goes on if home is about as near as other water`() {
        /** Where they are a day after 22, 32, if there is water at [behind], 32 and at their new home, 33, 32. */
        fun after(behind: Int, isMother: Boolean = false): Int {
            val s = peopleState(64)
            s.flow(s.addBody(), s.tile(behind, 32), s.tile(34, 31))
            val town = s.contentTown(s.tile(33, 32))
            val slot = s.person(s.tile(22, 32), town) { need(it, Need.THIRST, 80f) }
            if (isMother) {
                val child = s.person(s.tile(22, 32), town) { age(it, 1f) }
                s.humans.mother[child] = s.humans.id[slot]
            }
            s.humans.busy(slot, Purpose.TRAVEL, target = town.home)
            Village(s).days(1)
            return s.humans.tile[slot] % 64
        }
        assertEquals(26, after(behind = 12))
        assertEquals(26, after(behind = 14, isMother = true))
        assertEquals(18, after(behind = 16), "there is water more than a day nearer than home")
    }

    @Test
    fun `a way that is wet enough for a band is the way that its people take`() {
        var ways = 0
        for (seed in 1L..120L) {
            val rng = createRng(seed, Stream.WORLD_GEN)
            val s = peopleState(64)
            val sea = s.addBody(salt = 8f)
            val ponds = s.addBody()
            val from = s.tile(6 + rng.int(10), 6 + rng.int(52))
            val home = s.tile(40 + rng.int(18), 6 + rng.int(52))
            repeat(8) {
                val left = 12 + rng.int(24)
                val top = rng.int(50)
                val right = left + 2 + rng.int(8)
                val bottom = minOf(63, top + 2 + rng.int(24))
                for (y in top..bottom) for (x in left..right) s.flow(sea, s.tile(x, y))
            }
            repeat(10) { s.flow(ponds, s.tile(rng.int(64), rng.int(64))) }
            s.flow(ponds, from + 1, home + 1)
            val ctx = s.mapContext()
            if (!Walker(FakeOthers()).also { it.beginDay(s) }.leadsOnFoot(s, from, home, ctx, 12)) continue
            ways++

            val slot = s.person(from, s.contentTown(home))
            s.humans.busy(slot, Purpose.TRAVEL, target = home)
            val v = Village(s)
            var dry = 0
            while (s.humans.tile[slot] != home) {
                // Only the way counts here: whoever is thirsty, hungry or tired may turn aside
                for (need in Need.entries) s.humans.need(slot, need, 0f)
                v.days(1)
                dry = if (ctx.resources.distance(ResourceTag.FRESH_WATER, s.humans.tile[slot]) <= 5) 0 else dry + 1
                assertTrue(dry <= 3, "map $seed: $dry days without water, day ${s.tick}")
                assertTrue(s.tick < 40, "map $seed: nobody arrives")
            }
        }
        assertTrue(ways >= 15, "only $ways maps had a way, too few to show anything")
    }

    @Test
    fun `ground that takes twice as long counts twice for the thirst on the way`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(10, 31), s.tile(30, 31))
        s.paint(s.addMaterial(hardness = 8f), *IntArray(64 * 4) { s.tile(17 + it % 4, it / 4) })
        val ctx = s.mapContext()
        val walker = Walker(FakeOthers()).also { it.beginDay(s) }
        // 9 tiles from 16 to 24 are dry, and 4 of them are rock
        assertFalse(walker.leadsOnFoot(s, s.tile(10, 32), s.tile(30, 32), ctx, 12))
        assertTrue(walker.leadsOnFoot(s, s.tile(10, 32), s.tile(30, 32), ctx, 13))
    }

    @Test
    fun `a thirsty traveller who cannot get to the nearest water goes on home`() {
        val s = peopleState(64)
        // A spring in the middle of a salt lake, 8 tiles away. That of their home is further off
        val sea = s.addBody(salt = 8f)
        val spring = s.addBody()
        for (y in 29..35) for (x in 9..15) s.flow(sea, s.tile(x, y))
        s.flow(spring, s.tile(12, 32), s.tile(40, 31))
        val town = s.contentTown(s.tile(40, 32))
        val slot = s.person(s.tile(20, 32), town) { need(it, Need.THIRST, 90f) }
        s.humans.busy(slot, Purpose.TRAVEL, target = town.home)
        val v = Village(s)
        v.days(1)
        assertEquals(s.tile(24, 32), v.tile())
        v.days(3)
        assertEquals(36, v.tile() % 64)
    }

    @Test
    fun `on the way home they stop for food only when they must and when it pays`() {
        /** Whether someone 20 tiles from home gathers food where they are. */
        fun stops(hunger: Float, fatigue: Float = 0f, biomass: Int = 90, store: Float = 0f): Boolean {
            val s = peopleState(64)
            s.flow(s.addBody(), s.tile(31, 10), s.tile(9, 9))
            val town = s.town(s.tile(10, 10), food = store)
            s.grow(s.addPlant(edible = 8f), s.tile(30, 11), biomass)
            val slot = s.person(s.tile(30, 10), town) {
                need(it, Need.HUNGER, hunger)
                need(it, Need.FATIGUE, fatigue)
            }
            Village(s).days(1)
            return s.humans.doing[slot].toInt() == day(Instinct.EAT)
        }
        assertTrue(stops(hunger = 90f))
        assertFalse(stops(hunger = 80f), "home first")
        assertFalse(stops(hunger = 90f, biomass = 25), "a day of 1,2 food is not worth a day's delay")
        assertFalse(stops(hunger = 90f, fatigue = 100f), "nor is 2,4 at half the strength")
        assertFalse(stops(hunger = 90f, store = 50f), "there is food at home")
    }

    @Test
    fun `a target is never on the far side of water that they cannot cross`() {
        val s = peopleState()
        s.flowRow(s.addBody(), 10)
        val town = s.contentTown(s.tile(16, 14))
        val rule = FakeRule(where = { state, _ -> state.tile(16, 8) })
        val slot = s.person(s.tile(16, 12), town) { learnTo(it, "calculate") }
        val v = Village(s, Mode.STUDY to rule)
        v.days(9) { it.humans.needs.fill(0f) }
        assertEquals(0, rule.worked.size)
        assertTrue(s.humans.tile[slot] / 32 > 10)
    }

    @Test
    fun `work beside a tile that nobody can stand on is done from next to it`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 10))
        s.tick = 1
        val rule = FakeRule(where = { state, _ -> state.tile(16, 10) })
        val slot = s.person(s.tile(16, 12)) { learnTo(it, "calculate") }
        s.humans.busy(slot, Purpose.STUDY, "calculate", s.tile(16, 10))
        Village(s, Mode.STUDY to rule).days(1)
        assertEquals(listOf(s.tile(16, 11)), rule.worked.map { it.tile })
        assertEquals(0f, s.humans.need(slot, Need.THIRST))
    }
}
