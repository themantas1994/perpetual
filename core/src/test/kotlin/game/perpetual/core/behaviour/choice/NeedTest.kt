package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.build
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The table of needs in spec 4.5. */
class NeedTest {
    private fun need(s: SimState, slot: Int, p: Purpose, ctx: FakeContext = makeContext()): Float {
        // Each look is a day of its own, so that a test may change the state between two of them
        s.tick++
        return needFor(s, slot, p, ctx)
    }

    private fun assertNeed(expected: Float, s: SimState, slot: Int, p: Purpose, ctx: FakeContext = makeContext(), why: String = "") =
        assertEquals(expected, need(s, slot, p, ctx), 1e-3f, "$p $why")

    @Test
    fun `food is hunger, or how few days the store holds`() {
        val s = peopleState()
        val town = s.town(100, food = 6f)
        val slot = s.person(100, town) { need(it, Need.HUNGER, 40f) }
        s.person(100, town)
        assertNeed(70f, s, slot, Purpose.FOOD, why = "3 days for two")
        town.stock[Good.FOOD.ordinal] = 16f
        assertNeed(40f, s, slot, Purpose.FOOD, why = "8 days, so hunger is more")
        town.stock[Good.FOOD.ordinal] = 1000f
        assertNeed(40f, s, slot, Purpose.FOOD)
        assertNeed(100f, s, s.person(500), Purpose.FOOD, why = "without a store")
    }

    @Test
    fun `a child of 4 counts as 0,6 of an eater`() {
        val s = peopleState()
        val town = s.town(100, food = 8f)
        val slot = s.person(100, town)
        s.person(100, town) { age(it, 4f) }
        assertNeed(100f - 10f * 8f / 1.6f, s, slot, Purpose.FOOD)
    }

    @Test
    fun `water is thirst, or 60 without fresh water within 5`() {
        val s = peopleState()
        val slot = s.person(100) { need(it, Need.THIRST, 34f) }
        val ctx = makeContext()
        assertNeed(60f, s, slot, Purpose.WATER, ctx)
        ctx.resources.distances[ResourceTag.FRESH_WATER] = 6
        assertNeed(60f, s, slot, Purpose.WATER, ctx)
        ctx.resources.distances[ResourceTag.FRESH_WATER] = 5
        assertNeed(34f, s, slot, Purpose.WATER, ctx)
        s.humans.need(slot, Need.THIRST, 90f)
        assertNeed(90f, s, slot, Purpose.WATER, ctx)
    }

    @Test
    fun `warmth is cold, and 20 more on a cold night`() {
        val s = peopleState()
        val slot = s.person(s.tile(16, 16)) { need(it, Need.COLD, 30f) }
        s.setAir { copy(warmth = 9f) }
        assertNeed(30f, s, slot, Purpose.WARMTH)
        s.setAir { copy(warmth = 2f) }
        assertNeed(50f, s, slot, Purpose.WARMTH)
        s.humans.need(slot, Need.COLD, 95f)
        assertNeed(100f, s, slot, Purpose.WARMTH)
    }

    @Test
    fun `shelter is 60 without a home, else what the home lacks`() {
        val s = peopleState()
        val slot = s.person(100)
        assertNeed(60f, s, slot, Purpose.SHELTER)
        s.build(SiteType.HUT, 101, condition = 75)
        s.humans.home[slot] = 101
        assertNeed(25f, s, slot, Purpose.SHELTER)
        s.build(SiteType.STORE, 101)
        assertNeed(60f, s, slot, Purpose.SHELTER, why = "the home is a store now")
    }

    @Test
    fun `health is their own, that of a bonded person, or for a healer that of any patient`() {
        val s = peopleState()
        val town = s.town(100)
        val slot = s.person(100, town) { health[it] = 80f }
        val friend = s.person(100, town) { health[it] = 40f }
        val stranger = s.person(100, town) { health[it] = 10f }
        assertNeed(20f, s, slot, Purpose.HEALTH)

        s.minds.getValue(s.humans.id[slot]).bonds += Bond(s.humans.id[friend], BondKind.FRIEND, 30f)
        s.minds.getValue(s.humans.id[friend]).bonds += Bond(s.humans.id[slot], BondKind.FRIEND, 30f)
        assertNeed(60f, s, slot, Purpose.HEALTH)
        s.humans.settlement[friend] = -1
        assertNeed(20f, s, slot, Purpose.HEALTH, why = "the friend lives elsewhere")

        s.humans.learnTo(slot, "treatHerbs")
        assertNeed(90f, s, slot, Purpose.HEALTH)
        s.humans.settlement[stranger] = -1
        assertNeed(20f, s, slot, Purpose.HEALTH)
    }

    /** A wild wolf of this energy so many tiles from someone. */
    private fun wolfNear(tiles: Int, energy: Float = 39f, patch: SimState.(Int) -> Unit = {}): Pair<SimState, Int> {
        val s = peopleState()
        val wolf = s.addAnimalSpecies(size = 4f, temper = 3f)
        s.animalSpecies[wolf].eatsAnimals = intArrayOf(0)
        val slot = s.person(s.tile(16, 16))
        s.addAnimal(wolf, s.tile(16 + tiles, 16)).also { s.animals.energy[it] = energy }
        s.patch(slot)
        return s to slot
    }

    @Test
    fun `safety is 90 with a hungry dangerous animal within 3 tiles`() {
        fun safety(tiles: Int, energy: Float = 39f, patch: SimState.(Int) -> Unit = {}): Float {
            val (s, slot) = wolfNear(tiles, energy, patch)
            return need(s, slot, Purpose.SAFETY)
        }
        assertEquals(90f, safety(3))
        assertEquals(0f, safety(4))
        assertEquals(0f, safety(3, energy = 40f), "it is not hungry")
        assertEquals(0f, safety(3) { animals.owner[0] = 7 }, "it is tame")
        assertEquals(0f, safety(3) { animals.health[0] = 0f }, "it is dead")
        assertEquals(0f, safety(3) { animalSpecies[0].size = 3.9f }, "it is small")
        assertEquals(0f, safety(3) { animalSpecies[0].eatsAnimals = IntArray(0) }, "it eats plants")
        assertEquals(0f, safety(3) { animalSpecies[0].habitat = Habitat.WATER }, "it swims")
        assertEquals(0f, safety(3) { slot -> home(slot, humans.tile[slot]) }, "they are at home")
        assertEquals(90f, safety(3) { slot -> home(slot, humans.tile[slot] + 1) }, "their home is next door")
    }

    private fun SimState.home(slot: Int, tile: TileIndex) {
        build(SiteType.HUT, tile)
        humans.home[slot] = tile
    }

    @Test
    fun `danger is seen across the edge of a block`() {
        for (x in 5..18) {
            val s = peopleState()
            val wolf = s.addAnimalSpecies(size = 4f)
            s.animalSpecies[wolf].eatsAnimals = intArrayOf(0)
            s.addAnimal(wolf, s.tile(12, 12)).also { s.animals.energy[it] = 10f }
            val slot = s.person(s.tile(x, 14))
            assertNeed(if (x in 9..15) 90f else 0f, s, slot, Purpose.SAFETY, why = "at $x")
        }
    }

    @Test
    fun `safety is 90 near someone of another place who fought, else the rate of violence`() {
        val s = peopleState()
        val town = s.town(100).also { it.violenceRate = 0.25f }
        val slot = s.person(100, town)
        assertNeed(25f, s, slot, Purpose.SAFETY)
        val fighter = s.person(103) { doing[it] = Instinct.FIGHT_BODY.ordinal.toShort() }
        assertNeed(90f, s, slot, Purpose.SAFETY)
        assertNeed(0f, s, fighter, Purpose.SAFETY, why = "nobody fears themselves")
        s.humans.tile[fighter] = 104
        assertNeed(25f, s, slot, Purpose.SAFETY)
        s.humans.tile[fighter] = 103
        s.humans.settlement[fighter] = town.id
        assertNeed(25f, s, slot, Purpose.SAFETY, why = "a quarrel at home")
    }

    @Test
    fun `travel is 40 when home starves, else curiosity`() {
        val s = peopleState()
        val town = s.town(100)
        val slot = s.person(100, town) {
            trait(it, Trait.CURIOSITY, 0.8f)
            need(it, Need.HUNGER, 50f)
        }
        val other = s.person(100, town) { need(it, Need.HUNGER, 70f) }
        assertNeed(12f, s, slot, Purpose.TRAVEL, why = "60 on average is not over 60")
        s.humans.need(other, Need.HUNGER, 71f)
        assertNeed(40f, s, slot, Purpose.TRAVEL)
    }

    @Test
    fun `making is 50 with less than a tool for each adult, else 25`() {
        val s = peopleState()
        val town = s.town(100)
        val slot = s.person(100, town)
        s.person(100, town)
        s.person(100, town) { age(it, 17f) }
        town.stock[Good.TOOLS.ordinal] = 1.9f
        assertNeed(50f, s, slot, Purpose.MAKE)
        town.stock[Good.TOOLS.ordinal] = 2f
        assertNeed(25f, s, slot, Purpose.MAKE)
    }

    @Test
    fun `recording is 20, and up to 10 more with the share of scribes`() {
        val s = peopleState()
        val town = s.town(100)
        val slots = List(4) { s.person(100, town) }
        assertNeed(20f, s, slots[0], Purpose.RECORD)
        s.humans.learnTo(slots[1], "write")
        assertNeed(22.5f, s, slots[0], Purpose.RECORD)
        slots.forEach { s.humans.learnTo(it, "draw") }
        assertNeed(30f, s, slots[0], Purpose.RECORD)
    }

    @Test
    fun `study is curiosity, power is 40 where it is needed and missing`() {
        val s = peopleState()
        val town = s.town(100)
        val slot = s.person(100, town) { trait(it, Trait.CURIOSITY, 0.9f) }
        assertNeed(36f, s, slot, Purpose.STUDY)
        assertNeed(0f, s, slot, Purpose.POWER)
        val user = shippedTree.nodes.first { node -> node.needs.any { it == 1 shl ResourceTag.POWER.ordinal } }
        s.person(100, town) { learn(it, user.id) }
        val ctx = makeContext()
        assertNeed(40f, s, slot, Purpose.POWER, ctx)
        ctx.resources.distances[ResourceTag.POWER] = 5
        assertNeed(0f, s, slot, Purpose.POWER, ctx)
    }

    /** Someone who can signal and knows how to throw, and [pupils] who can signal but not throw. */
    private fun lesson(pupils: Int, at: Int = 103, patch: SimState.(List<Int>) -> Unit = {}): Float {
        val s = peopleState()
        val teacher = s.person(100) {
            learn(it, "gestures", "throwing")
            trait(it, Trait.SOCIABILITY, 0.5f)
        }
        val slots = List(pupils) { s.person(at) { learn(it, "gestures") } }
        s.patch(slots)
        val ctx = makeContext()
        ctx.resources.distances[ResourceTag.STONE] = 1
        return need(s, teacher, Purpose.TEACH, ctx)
    }

    @Test
    fun `teaching is 30 times sociability for each pupil within 3 who could learn`() {
        assertEquals(0f, lesson(0))
        assertEquals(15f, lesson(1))
        assertEquals(30f, lesson(2))
        assertEquals(60f, lesson(4))
        assertEquals(60f, lesson(9), "4 is the most that counts")
        assertEquals(0f, lesson(1, at = 104), "too far away")
        assertEquals(0f, lesson(1) { (pupil) -> humans.learn(pupil, "throwing") }, "nothing left to learn")
        assertEquals(0f, lesson(1) { (pupil) -> humans.age(pupil, 5f) }, "too young for it")
        assertEquals(0f, lesson(1) { (pupil) -> humans.health[pupil] = 0f }, "dead")
    }

    @Test
    fun `what cannot be shown needs speech on both sides`() {
        fun need(teacherSpeaks: Boolean, pupilSpeaks: Boolean): Float {
            val s = peopleState()
            val teacher = s.person(100) {
                learn(it, "gestures", "pounding", "ore-finding")
                if (teacherSpeaks) learn(it, "speech")
            }
            s.person(100) {
                learn(it, "gestures", "pounding")
                if (pupilSpeaks) learn(it, "speech")
            }
            val ctx = makeContext()
            ctx.resources.distances[ResourceTag.COPPER] = 1
            return needFor(s, teacher, Purpose.TEACH, ctx)
        }
        assertEquals(15f, need(teacherSpeaks = true, pupilSpeaks = true))
        assertEquals(0f, need(teacherSpeaks = true, pupilSpeaks = false))
        assertEquals(0f, need(teacherSpeaks = false, pupilSpeaks = true))
    }

    @Test
    fun `the resources and the earlier nodes of a lesson count too`() {
        fun need(copper: Boolean, earlier: Boolean): Float {
            val s = peopleState()
            val teacher = s.person(100) { learn(it, "gestures", "speech", "ore-finding") }
            s.person(100) {
                learn(it, "gestures", "speech")
                if (earlier) learn(it, "pounding")
            }
            val ctx = makeContext()
            if (copper) ctx.resources.distances[ResourceTag.COPPER] = 1
            return needFor(s, teacher, Purpose.TEACH, ctx)
        }
        assertEquals(15f, need(copper = true, earlier = true))
        assertEquals(0f, need(copper = false, earlier = true))
        assertEquals(0f, need(copper = true, earlier = false))
    }

    @Test
    fun `every need is from 0 to 100 for anyone`() {
        val s = peopleState()
        val town = s.town(100)
        repeat(20) { i ->
            s.person(90 + i, if (i % 2 == 0) town else null) { slot ->
                for (need in Need.entries) need(slot, need, 100f)
                health[slot] = i * 5f
                for (trait in Trait.entries) trait(slot, trait, 1f)
                shippedTree.nodes.filter { it.index % 3 == i % 3 }.forEach { learn(slot, it.id) }
            }
        }
        for (p in Purpose.entries) {
            for (slot in 0 until 20) assertTrue(needFor(s, slot, p, makeContext()) in 0f..100f, "$p of $slot")
        }
    }
}
