package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.biomass
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.grow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What kept bands from living: stripped land, water that nobody drinks, water that cuts people off, and what follows from it. */
class HardshipTest {
    /** A day's rise of thirst and the harm of it, as `LifecycleSystem` has them. */
    private fun thirstRises(s: SimState) {
        for (slot in 0 until s.humans.count) {
            val thirst = minOf(100f, s.humans.need(slot, Need.THIRST) + 34f)
            s.humans.need(slot, Need.THIRST, thirst)
            if (thirst >= 100f) s.humans.hurt(slot, DeathCause.THIRST, 30f)
        }
    }

    private fun hungerRises(s: SimState) {
        for (slot in 0 until s.humans.count) {
            val hunger = minOf(100f, s.humans.need(slot, Need.HUNGER) + 14f)
            s.humans.need(slot, Need.HUNGER, hunger)
            if (hunger >= 100f) s.humans.hurt(slot, DeathCause.HUNGER, 3f)
        }
    }

    // ---- Foragers leave something standing

    @Test
    fun `foragers leave 4 biomass of every plant on a tile`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val plant = s.addPlant(edible = 8f)
        s.grow(plant, s.tile(18, 16), 60)
        s.grow(plant, s.tile(15, 15), 4)
        val town = s.contentTown(s.tile(16, 16), food = 0f)
        s.person(town.home, town) { need(it, Need.HUNGER, 90f) }
        // What a day takes shrinks with what stands, so it is weeks before a stripping forager gets near the end
        Village(s).days(60) {
            it.humans.need(0, Need.HUNGER, 90f)
            town.stock[0] = 0f
        }
        assertTrue(s.biomass(plant, s.tile(18, 16)) in 4..12, "${s.biomass(plant, s.tile(18, 16))} left of 60")
        assertEquals(4, s.biomass(plant, s.tile(15, 15)))
    }

    @Test
    fun `carrion beside stripped plants is eaten`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val plant = s.addPlant(edible = 8f)
        for (y in 13..19) for (x in 13..19) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 4)
        s.world.carrion[s.tile(17, 16)] = 2
        val town = s.contentTown(s.tile(16, 16), food = 0f)
        val slot = s.person(town.home, town) { need(it, Need.HUNGER, 60f) }
        Village(s).days(3)
        assertTrue(s.world.carrion[s.tile(17, 16)] < 2, "the carrion lies there still")
        assertTrue(s.humans.need(slot, Need.HUNGER) < 60f)
        assertEquals(4, s.biomass(plant, s.tile(16, 16)))
    }

    @Test
    fun `light or no light, nobody gets more food than half the biomass that can be taken`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val plant = s.addPlant(edible = 8f)
        for (y in 13..19) for (x in 13..19) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 4)
        s.grow(plant, s.tile(17, 16), 6)
        val town = s.contentTown(s.tile(16, 16), food = 0f)
        town.aid[Aid.LIGHT.ordinal] = 0.1f
        val slot = s.person(town.home, town) { need(it, Need.HUNGER, 50f) }
        Village(s).days(1)
        val got = town.stock[Good.FOOD.ordinal] + (50f - s.humans.need(slot, Need.HUNGER)) / 14f
        assertTrue(got > 0.9f && got <= 1.001f, "$got food from 2 biomass")
    }

    // ---- Drinking where the walk ends

    @Test
    fun `whoever walks to within 5 tiles of water drinks there, whatever they walk for`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(33, 20))
        val town = s.contentTown(s.tile(32, 20))
        s.tick = 1
        val slot = s.person(s.tile(24, 20), town) {
            need(it, Need.THIRST, 68f)
            health[it] = 60f
        }
        s.humans.busy(slot, Purpose.TRAVEL, target = town.home)
        Village(s).days(1, ::thirstRises)
        assertEquals(s.tile(28, 20), s.humans.tile[slot])
        assertEquals(34f, s.humans.need(slot, Need.THIRST), "drank where the walk ended")
        assertEquals(60f, s.humans.health[slot])
    }

    @Test
    fun `a child who follows its mother to water drinks there too`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(33, 20))
        val town = s.contentTown(s.tile(32, 20))
        s.tick = 1
        val mother = s.person(s.tile(24, 20), town) { need(it, Need.THIRST, 68f) }
        val child = s.person(s.tile(24, 20), town) {
            age(it, 3f)
            this.mother[it] = id[mother]
            need(it, Need.THIRST, 68f)
        }
        s.humans.busy(mother, Purpose.TRAVEL, target = town.home)
        Village(s).days(1, ::thirstRises)
        assertEquals(s.tile(28, 20), s.humans.tile[child])
        assertEquals(34f, s.humans.need(child, Need.THIRST))
        assertEquals(100f, s.humans.health[child])
    }

    @Test
    fun `a parched child goes all the way to its mother, who is near water`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(33, 20))
        val town = s.contentTown(s.tile(20, 20))
        s.tick = 1
        val mother = s.person(s.tile(28, 20), town)
        val child = s.person(s.tile(27, 20), town) {
            age(it, 3f)
            this.mother[it] = id[mother]
            need(it, Need.THIRST, 68f)
        }
        s.humans.busy(mother, Purpose.HEALTH, target = s.tile(28, 20))
        Village(s).days(1)
        assertEquals(s.tile(28, 20), s.humans.tile[child])
        assertEquals(0f, s.humans.need(child, Need.THIRST))
    }

    @Test
    fun `the parched go for water before they eat, however hungry they are and good at finding food`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(20, 20))
        val plant = s.addPlant(edible = 8f)
        for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) s.grow(plant, t, 60)
        repeat(20) {
            s.person(s.tile(28, 20)) {
                need(it, Need.THIRST, 80f)
                need(it, Need.HUNGER, 100f)
                learnTo(it, "butcher", skill = 100)
            }
        }
        val v = Village(s, Mode.HARVEST_ANIMAL to FakeRule())
        v.days(1)
        for (slot in 0 until 20) assertEquals(0f, s.humans.need(slot, Need.THIRST), "slot $slot")
    }

    @Test
    fun `whoever flees to within 5 tiles of water drinks there`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(7, 16))
        val wolf = s.addAnimalSpecies(size = 4f)
        s.animalSpecies[wolf].eatsAnimals = intArrayOf(0)
        s.animals.energy[s.addAnimal(wolf, s.tile(18, 16))] = 10f
        val slot = s.person(s.tile(16, 16)) { need(it, Need.THIRST, 50f) }
        Village(s).days(1)
        assertEquals(12, s.humans.tile[slot] % 32)
        assertEquals(0f, s.humans.need(slot, Need.THIRST))
    }

    @Test
    fun `whoever escapes a fire to within 5 tiles of water drinks there`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(8, 16))
        for (y in 0 until 32) for (x in 14 until 32) s.world.fireDays[s.tile(x, y)] = 2
        val slot = s.person(s.tile(16, 16)) { need(it, Need.THIRST, 50f) }
        Village(s).days(1)
        assertEquals(13, s.humans.tile[slot] % 32)
        assertEquals(0f, s.humans.need(slot, Need.THIRST))
    }

    // ---- Mothers go to water

    /** A mother or a woman with child, parched, with home and its water 14 tiles one way and other water 7 tiles the other. */
    private fun parched(health: Float, pregnant: Boolean): Pair<SimState, Int> {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(33, 20), s.tile(12, 20))
        val town = s.contentTown(s.tile(32, 20))
        val slot = s.person(s.tile(19, 19), town) {
            sex[it] = Sex.F.ordinal.toByte()
            need(it, Need.THIRST, 100f)
            this.health[it] = health
            if (pregnant) dueTick[it] = 200
        }
        if (!pregnant) {
            s.person(s.tile(19, 19), town) {
                age(it, 3f)
                mother[it] = id[slot]
                need(it, Need.THIRST, 100f)
            }
        }
        return s to slot
    }

    @Test
    fun `a parched woman with child or a small child walks to the water and lives`() {
        for (pregnant in listOf(true, false)) {
            for (health in listOf(100f, 30f)) {
                val (s, slot) = parched(health, pregnant)
                val v = Village(s)
                val case = "pregnant $pregnant, health $health"
                v.days(1, ::thirstRises)
                assertTrue(apart(s, s.humans.tile[slot], s.tile(12, 20)) <= 5, "$case: not at the water")
                assertEquals(health, s.humans.health[slot], "$case: harmed on the way")
                v.days(9, ::thirstRises)
                for (i in 0 until s.humans.count) assertTrue(s.humans.health[i] > 0f, "$case: $i died")
            }
        }
    }

    // ---- Home across the water

    @Test
    fun `water between them and home does not count as being at home`() {
        val s = peopleState(64)
        val river = s.addBody()
        for (y in 31..33) {
            s.flowRow(river, y)
            s.world.water[s.tile(36, y)] = 0
        }
        val town = s.contentTown(s.tile(20, 30), food = 0f)
        val plant = s.addPlant(edible = 8f)
        for (y in 24..28) for (x in 14..26) s.grow(plant, s.tile(x, y), 60)
        val slot = s.person(s.tile(20, 34), town) { need(it, Need.HUNGER, 60f) }
        val v = Village(s)
        fun isHomeSide() = s.humans.tile[slot] / 64 < 31
        // 16 tiles to the ford and as far back: 8 days to walk home, and on the 9th she gathers
        v.days(8, ::hungerRises)
        assertTrue(isHomeSide() && apart(s, s.humans.tile[slot], town.home) <= 5, "not home")
        v.days(1, ::hungerRises)
        assertTrue(isHomeSide())
        assertEquals(day(Instinct.EAT), s.humans.doing[slot].toInt())
    }

    // ---- Thirsty travellers go on

    /** Water 14 tiles behind, a pond 15 ahead beside the way, and home with water 31 tiles ahead. */
    private fun traveller(hunger: Float = 0f, food: Boolean = false): Triple<SimState, Int, TileIndex> {
        val s = peopleState(64)
        val river = s.addBody()
        s.flow(river, s.tile(16, 20), s.tile(45, 20), s.tile(62, 20))
        val town = s.contentTown(s.tile(61, 20), food = if (food) 0f else 10_000f)
        if (food) {
            val plant = s.addPlant(edible = 8f)
            for (x in 29..33) s.grow(plant, s.tile(x, 22), 90)
        }
        val slot = s.person(s.tile(30, 20), town) {
            need(it, Need.THIRST, 70f)
            need(it, Need.HUNGER, hunger)
        }
        return Triple(s, slot, town.home)
    }

    @Test
    fun `whoever is thirsty on the way home does not turn back when there is water ahead`() {
        val (s, slot, home) = traveller()
        val v = Village(s)
        repeat(8) {
            val x = s.humans.tile[slot] % 64
            v.days(1, ::thirstRises)
            assertTrue(s.humans.tile[slot] % 64 >= x, "turned back on day ${s.tick}")
        }
        assertTrue(apart(s, s.humans.tile[slot], home) <= 1, "still ${apart(s, s.humans.tile[slot], home)} tiles from home")
        assertTrue(s.humans.health[slot] > 0f)
    }

    @Test
    fun `nor do they stop for food while they are parched`() {
        val (s, slot, _) = traveller(hunger = 90f, food = true)
        val v = Village(s)
        v.days(1, ::thirstRises)
        assertNotEquals(day(Instinct.EAT), s.humans.doing[slot].toInt())
        assertEquals(34, s.humans.tile[slot] % 64)
    }

    @Test
    fun `water in a channel at home counts for whoever is thirsty on the way there`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(22, 20), s.tile(46, 4))
        for (y in 5..19) s.build(SiteType.CHANNEL, s.tile(46, y))
        val town = s.contentTown(s.tile(47, 20))
        val slot = s.person(s.tile(27, 20), town)
        val v = Village(s)
        v.days(5, ::thirstRises)
        assertTrue(apart(s, s.humans.tile[slot], town.home) <= 5, "at ${s.humans.tile[slot] % 64}, not home")
        assertEquals(70f, s.humans.health[slot])
        v.days(10, ::thirstRises)
        assertTrue(apart(s, s.humans.tile[slot], town.home) <= 5, "left home again")
        assertEquals(70f, s.humans.health[slot])
    }

    @Test
    fun `whoever is parched far from any water wants it above all`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 22))
        val slot = s.person(s.tile(16, 16)) { need(it, Need.THIRST, 66f) }
        assertEquals(100f, needFor(s, slot, Purpose.WATER, s.mapContext()))
    }

    @Test
    fun `whoever finds no water to go to goes home to it instead of resting`() {
        val s = peopleState(64)
        // A pond 10 tiles off, ringed by a flood, and water by a home that is further off but on the way
        s.flow(s.addBody(), s.tile(20, 20), s.tile(45, 20))
        for (y in 19..21) for (x in 19..21) if (x != 20 || y != 20) s.world.floodDays[s.tile(x, y)] = 100
        val town = s.contentTown(s.tile(44, 20))
        val slot = s.person(s.tile(30, 20), town) {
            need(it, Need.THIRST, 66f)
            health[it] = 70f
            home[it] = town.home
        }
        val v = Village(s)
        v.days(3, ::thirstRises)
        assertTrue(apart(s, s.humans.tile[slot], s.tile(45, 20)) <= 5, "at ${s.humans.tile[slot] % 64}")
        assertTrue(s.humans.health[slot] > 0f, "died of thirst")
        assertEquals(34f, s.humans.need(slot, Need.THIRST), "drank there, before the day's rise")
    }

    // ---- Places that people avoid

    /** A home with water beside it and one place of food, of which they have the worst memories. */
    private fun dreaded(hunger: Float): Pair<SimState, Int> {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val plant = s.addPlant(edible = 8f)
        s.grow(plant, s.tile(18, 16), 90)
        val town = s.contentTown(s.tile(16, 16), food = 0f)
        s.person(town.home, town) { need(it, Need.HUNGER, hunger) }
        val v = Village(s)
        v.parts.feelings[s.tile(18, 16)] = -500f
        v.days(1)
        return s to s.biomass(plant, s.tile(18, 16))
    }

    @Test
    fun `instincts avoid a dreaded place too, unless hunger drives them`() {
        assertEquals(90, dreaded(hunger = 40f).second)
        assertTrue(dreaded(hunger = 70f).second < 90)
    }

    @Test
    fun `nor does work take anyone to a dreaded place, unless hunger or thirst drives them`() {
        fun chosen(hunger: Float): Int {
            val s = peopleState()
            s.flow(s.addBody(), s.tile(16, 17))
            // An empty store and nothing to forage: to trade is the one way to food
            val town = s.contentTown(s.tile(16, 16), food = 0f)
            val rule = FakeRule(where = { state, _ -> state.tile(18, 16) })
            val slot = s.person(town.home, town) {
                learnTo(it, "trade")
                home[it] = town.home
                need(it, Need.HUNGER, hunger)
            }
            val v = Village(s, Mode.TRADE to rule)
            v.parts.feelings[s.tile(18, 16)] = -500f
            v.days(1)
            return s.humans.action[slot].toInt()
        }
        assertEquals(-1, chosen(hunger = 40f))
        assertEquals(action("trade").index, chosen(hunger = 70f))
    }

    @Test
    fun `nobody avoids their own home`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val town = s.town(s.tile(16, 16), food = 10_000f)
        val slot = s.person(s.tile(19, 16), town) { need(it, Need.COLD, 60f) }
        val v = Village(s)
        v.parts.feelings[town.home] = -500f
        v.days(1)
        assertEquals(town.home, s.humans.target[slot])
    }

    // ---- Boats

    /** Somebody who set out by raft for [to], with wood wherever there is land. */
    private fun sailor(s: SimState, from: TileIndex, to: TileIndex): Pair<Village, FakeRule> {
        val wood = s.addPlant(woody = 9f)
        for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) s.grow(wood, t, 50)
        val rule = FakeRule(where = { _, _ -> to })
        s.tick = 1
        val slot = s.person(from) { learnTo(it, "raft") }
        s.humans.busy(slot, Purpose.TRAVEL, "raft", to)
        val v = Village(s, Mode.CROSS_WATER to rule)
        v.parts.waterSpeed = 8f
        v.parts.waterRange = 15
        return v to rule
    }

    @Test
    fun `every day on the water is a day of the raft, out of reach of wood as well`() {
        val s = peopleState(64)
        val sea = s.addBody()
        for (y in 10 until 35) s.flowRow(sea, y)
        val (v, rule) = sailor(s, s.tile(16, 9), s.tile(16, 35))
        v.days(6) { it.humans.needs.fill(0f) }
        assertEquals(4, rule.worked.size, "25 tiles at 8 a day")
        assertEquals(s.tile(16, 35), s.humans.tile[0])
    }

    @Test
    fun `whoever chose a raft and came on dry feet does not use it`() {
        val s = peopleState(64)
        s.flowRow(s.addBody(), 20)
        val (v, rule) = sailor(s, s.tile(16, 10), s.tile(16, 16))
        v.days(3) { it.humans.needs.fill(0f) }
        assertEquals(s.tile(16, 16), s.humans.tile[0])
        assertEquals(0, rule.worked.size)
    }

    // ---- Water works

    @Test
    fun `those who know how want water works in a settlement beside a river`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val town = s.contentTown(s.tile(16, 16))
        val supply = shippedTree.actions.first { it.mode == Mode.SUPPLY_WATER }.id
        val clean = shippedTree.actions.first { it.mode == Mode.CLEAN_WATER }.id
        val none = s.person(town.home, town)
        val builder = s.person(town.home, town) { learnTo(it, supply) }
        val cleaner = s.person(town.home, town) { learnTo(it, clean) }
        val loner = s.person(town.home) { learnTo(it, supply) }
        val thirsty = s.person(town.home, town) {
            learnTo(it, supply)
            need(it, Need.THIRST, 40f)
        }
        val ctx = s.mapContext()
        assertEquals(0f, needFor(s, none, Purpose.WATER, ctx))
        assertEquals(10f, needFor(s, builder, Purpose.WATER, ctx))
        assertEquals(10f, needFor(s, cleaner, Purpose.WATER, ctx))
        assertEquals(0f, needFor(s, loner, Purpose.WATER, ctx))
        assertEquals(40f, needFor(s, thirsty, Purpose.WATER, ctx))
    }
}
