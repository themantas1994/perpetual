package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.biomass
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Hunger, foraging and sharing (spec 4.3, 4.4, 4.8). */
class EatingTest {
    private fun SimState.hungry(town: Settlement?, hunger: Float, years: Float = 20f): Int = person(tile(16, 16), town) {
        need(it, Need.HUNGER, hunger)
        age(it, years, tick)
    }

    private fun SimState.hunger(slot: Int) = humans.need(slot, Need.HUNGER)

    private val Settlement.food get() = stock[Good.FOOD.ordinal]

    /** A town with water beside it, so that nobody has to look for it. */
    private fun fed(food: Float, patch: SimState.(Settlement) -> Unit): Pair<SimState, Settlement> {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val town = s.contentTown(s.tile(16, 16), food)
        s.patch(town)
        return s to town
    }

    @Test
    fun `1 food takes 14 hunger away, up to 3 a day`() {
        val (s, town) = fed(food = 100f) {
            hungry(it, 14f)
            hungry(it, 28f)
            hungry(it, 90f)
        }
        Village(s).days(1)
        assertEquals(0f, s.hunger(0), 1e-4f)
        assertEquals(0f, s.hunger(1), 1e-4f)
        assertEquals(48f, s.hunger(2), 1e-4f)
        assertEquals(94f, town.food, 1e-3f)
        assertEquals(listOf(1f, 2f, 3f), s.humans.foodDebt.take(3))
        assertEquals(1, s.humans.did(0, Instinct.EAT.ordinal))
    }

    @Test
    fun `a child under 12 is full with 0,4 and 0,05 a year of that`() {
        val (s, town) = fed(food = 100f) {
            hungry(it, 14f, years = 4f)
            hungry(it, 14f, years = 11.9f)
            hungry(it, 14f, years = 12f)
        }
        Village(s).days(1)
        for (slot in 0..2) assertEquals(0f, s.hunger(slot), 1e-4f)
        assertEquals(100f - (0.6f + 0.95f + 1f), town.food, 1e-3f)
    }

    @Test
    fun `prepared food feeds more, for as many as it was prepared for`() {
        val (s, town) = fed(food = 100f) { town ->
            repeat(4) { hungry(town, 14f) }
            town.aid[Aid.MEAL_GAIN.ordinal] = 0.3f
            town.aid[Aid.MEALS.ordinal] = 2f
        }
        Village(s).days(1)
        assertEquals(100f - 4 / 1.15f, town.food, 1e-3f)
    }

    @Test
    fun `where food is counted, sharing makes it go further`() {
        val (s, town) = fed(food = 100f) { town ->
            repeat(4) { hungry(town, 14f) }
            town.aid[Aid.LEDGER.ordinal] = 0.25f
        }
        Village(s).days(1)
        assertEquals(100f - 4 / 1.25f, town.food, 1e-3f)
        assertEquals(0f, s.hunger(0), 1e-3f)
    }

    @Test
    fun `the store feeds those within reach of it only`() {
        val (s, town) = fed(food = 100f) {
            hungry(it, 28f)
            hungry(it, 28f)
        }
        s.humans.tile[0] = s.tile(16, 10)
        s.humans.busy(0, Purpose.TRAVEL, target = s.tile(16, 0))
        s.tick = 1
        Village(s).days(1)
        assertEquals(28f, s.hunger(0))
        assertEquals(98f, town.food, 1e-3f)
    }

    /** What each of four people has left of a hunger of 42 when [food] is found today and nobody else has any. */
    private fun shared(food: Float, patch: SimState.(Settlement) -> Unit = {}): Pair<SimState, Village> {
        val (s, _) = fed(food = 0f) { town ->
            hungry(town, 42f)
            hungry(town, 42f)
            hungry(town, 42f)
            hungry(town, 42f, years = 10f)
            // Whatever they plan, the first of them brings the food
            humans.learnTo(0, "calculate")
            patch(town)
        }
        s.tick = 1
        s.humans.busy(0, Purpose.STUDY, "calculate", s.tile(16, 16))
        for (slot in 1..3) s.humans.busy(slot, Purpose.HEALTH, target = s.tile(16, 16))
        val rule = FakeRule(does = { state, slot, _, _ -> state.settlement(state.humans.settlement[slot])!!.stock[0] += food })
        val v = Village(s, Mode.STUDY to rule)
        v.days(1)
        return s to v
    }

    @Test
    fun `too little food goes to children, then the finder, then those close to the finder`() {
        fun SimState.bond(a: Int, b: Int, strength: Float) {
            minds.getValue(humans.id[a]).bonds += Bond(humans.id[b], BondKind.FRIEND, strength)
            minds.getValue(humans.id[b]).bonds += Bond(humans.id[a], BondKind.FRIEND, strength)
        }
        val child = 3 * 0.9f
        val (first, _) = shared(food = child)
        assertEquals(listOf(42f, 42f, 42f, 0f), List(4) { StrictMath.round(first.hunger(it)).toFloat() })
        val (second, _) = shared(food = child + 3f)
        assertEquals(listOf(0f, 42f, 42f, 0f), List(4) { StrictMath.round(second.hunger(it)).toFloat() })
        val (third, _) = shared(food = child + 6f) { bond(0, 2, 30f) }
        assertEquals(listOf(0f, 42f, 0f, 0f), List(4) { StrictMath.round(third.hunger(it)).toFloat() })
        val (fourth, _) = shared(food = child + 6f) { bond(0, 2, -30f) }
        assertEquals(listOf(0f, 0f, 42f, 0f), List(4) { StrictMath.round(fourth.hunger(it)).toFloat() })
    }

    @Test
    fun `what a day's work puts in the store is taken off the debt`() {
        val (s, _) = shared(food = 5f) { humans.foodDebt[0] = 8f }
        // 8 owed, 5 brought; the child has 2,7 and the finder the rest
        assertEquals(8f - 5f + 2.3f, s.humans.foodDebt[0], 1e-3f)
        val (paid, _) = shared(food = 100f) { humans.foodDebt[0] = 1f }
        assertEquals(3f, paid.humans.foodDebt[0], 1e-3f)
    }

    @Test
    fun `sharing in a famine makes a bond of 8 with the neediest`() {
        val (s, v) = shared(food = 6f) { for (slot in 0..3) humans.need(slot, Need.HUNGER, 69f) }
        assertEquals(listOf(Triple(s.humans.id[0], s.humans.id[3], 8f)), v.parts.bonded)
        val (_, calm) = shared(food = 6f)
        assertEquals(0, calm.parts.bonded.size, "42 is no famine")
    }

    @Test
    fun `foraging gives 1,5 food by biomass and value, and takes 2 biomass for each`() {
        fun forage(biomass: Int, edible: Float, years: Float = 20f): Pair<Float, Int> {
            var plant = 0
            val (s, town) = fed(food = 0f) {
                plant = addPlant(edible = edible)
                grow(plant, tile(18, 16), biomass)
                hungry(it, 0f, years)
            }
            s.tick = 1
            s.humans.age(0, years, 1)
            s.humans.busy(0, Purpose.FOOD, target = s.tile(18, 16))
            Village(s).days(1)
            return town.food to biomass - s.biomass(plant, s.tile(18, 16))
        }
        val (full, taken) = forage(biomass = 80, edible = 8f)
        assertEquals(2.4f, full, 1e-3f)
        assertTrue(taken in 4..5, "2,4 food is 4,8 biomass, not $taken")
        assertEquals(1.5f * 0.5f * 1.6f, forage(biomass = 25, edible = 8f).first, 1e-3f)
        assertEquals(1.5f * 0.6f, forage(biomass = 60, edible = 3f).first, 1e-3f)
        assertEquals(1.2f, forage(biomass = 80, edible = 8f, years = 9f).first, 1e-3f)
    }

    @Test
    fun `foraging counts all that can be eaten within 3 tiles, the best of it first`() {
        /** The food of one day for somebody at 16, 16, and the biomass that is gone after it. */
        fun forage(patch: SimState.() -> Unit): Pair<Float, Int> {
            val (s, town) = fed(food = 0f) {
                hungry(it, 0f)
                patch()
            }
            val before = s.plants.sumOf { it.toInt() }
            s.tick = 1
            s.humans.busy(0, Purpose.FOOD, target = s.tile(16, 16))
            Village(s).days(1)
            return town.food to before - s.plants.sumOf { it.toInt() }
        }
        val (thin, taken) = forage { addPlant(edible = 8f).let { grain -> for (x in 14..18) for (y in 15..16) grow(grain, tile(x, y), 5) } }
        assertEquals(2.4f, thin, 1e-3f, "10 tiles of 5 are as good as one of 50")
        assertTrue(taken in 4..5, "$taken")
        val edge = forage { addPlant(edible = 8f).let { grain -> for (x in 19..20) grow(grain, tile(x, 16), 25) } }.first
        assertEquals(1.2f, edge, 1e-3f, "the tile 4 away does not count")
        val mixed = forage {
            grow(addPlant(edible = 1f), tile(16, 16), 90)
            grow(addPlant(edible = 8f), tile(18, 18), 25)
        }.first
        assertEquals(1.2f + 0.15f, mixed, 1e-3f, "half of the 50 is grain, the rest grass")
    }

    @Test
    fun `people at home gather from up to 8 tiles away but stay within the 5 that count as home`() {
        // Food for one day at a time, further and further round the edge of what can be gathered from home
        for ((x, y) in listOf(24 to 16, 24 to 24, 16 to 24, 8 to 24, 8 to 8, 24 to 8)) {
            val (s, town) = fed(food = 0f) {
                hungry(it, 40f)
                grow(addPlant(edible = 8f), tile(x, y), 90)
            }
            // They come from the far side of that food
            s.humans.tile[0] = s.tile(if (x > 16) 21 else 11, if (y > 16) 21 else 11)
            Village(s).days(3)
            assertTrue(apart(s, s.humans.tile[0], town.home) <= 5, "food at $x, $y")
            assertTrue(apart(s, s.humans.tile[0], s.tile(x, y)) <= 3, "food at $x, $y")
            assertTrue(s.hunger(0) < 40f, "food at $x, $y")
        }
        // From 6 tiles away they come back to 5 before they gather
        val (s, town) = fed(food = 0f) {
            hungry(it, 40f)
            grow(addPlant(edible = 8f), tile(24, 16), 90)
        }
        s.humans.tile[0] = s.tile(23, 16)
        s.tick = 1
        s.humans.busy(0, Purpose.FOOD, target = s.tile(24, 16))
        Village(s).days(1)
        assertTrue(apart(s, s.humans.tile[0], town.home) <= 5)
    }

    @Test
    fun `whatever water is about, those at home come to the food that can be gathered from there`() {
        var tried = 0
        for (seed in 1L..600L) {
            val rng = createRng(seed, Stream.WORLD_GEN)
            val s = peopleState()
            val home = s.tile(16, 16)
            // Rivers that wind about the home
            val river = s.addBody()
            repeat(4) {
                var x = 7 + rng.int(19)
                var y = 7 + rng.int(19)
                repeat(12) {
                    if (s.tile(x, y) != home) s.flow(river, s.tile(x, y))
                    if (rng.chance(0.5f)) x = (x + rng.int(3) - 1).coerceIn(1, 30) else y = (y + rng.int(3) - 1).coerceIn(1, 30)
                }
            }
            val ground = HomeGround().also { it.walkAround(s, home) }
            val food = s.tile(8 + rng.int(17), 8 + rng.int(17))
            if (s.world.water[food].toInt() != 0 || !ground.canGather(food)) continue
            tried++
            s.grow(s.addPlant(edible = 8f), food, 90)
            val town = s.contentTown(home, food = 0f)
            val walker = Walker(FakeOthers()).also { it.beginDay(s) }
            val slot = s.person(home, town)
            val v = Village(s)
            for (start in 0 until s.world.tiles step 7) {
                if (apart(s, start, home) > 5 || isInWater(s, start) || !walker.leadsOnFoot(s, start, home, v.ctx, 99)) continue
                s.humans.tile[slot] = start
                s.humans.purpose[slot] = -1
                s.humans.need(slot, Need.HUNGER, 60f)
                s.humans.need(slot, Need.FATIGUE, 0f)
                town.stock[Good.FOOD.ordinal] = 0f
                s.plants[food * 24] = 90
                v.days(8)
                val at = s.humans.tile[slot]
                assertTrue(
                    s.hunger(slot) < 60f,
                    "map $seed: food at ${food % 32}, ${food / 32}, from ${start % 32}, ${start / 32} to ${at % 32}, ${at / 32}",
                )
            }
        }
        assertTrue(tried > 100, "$tried")
    }

    @Test
    fun `people alone eat what they find where they are, and take no more than they need`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val plant = s.addPlant(edible = 8f)
        s.grow(plant, s.tile(16, 15), 80)
        val slot = s.hungry(null, 14f)
        Village(s).days(1)
        assertEquals(0f, s.hunger(slot), 1e-3f)
        assertEquals(78, s.biomass(plant, s.tile(16, 15)))
        assertEquals(0f, s.humans.foodDebt[slot])
    }

    @Test
    fun `food behind a river that runs at a slant does not keep people from what they can reach`() {
        val s = peopleState()
        val river = s.addBody()
        for (i in 0 until 32) s.flow(river, s.tile(i, 31 - i))
        val town = s.contentTown(s.tile(18, 18), food = 0f)
        val plant = s.addPlant(edible = 8f)
        // Little on this side, much on the other: from 4 tiles beyond the river on, which nobody can gather from here
        for (t in 0 until s.world.tiles) {
            val beyond = 31 - t % 32 - t / 32
            if (beyond in -12..-1) s.grow(plant, t, 15)
            if (beyond in 6..12) s.grow(plant, t, 90)
        }
        repeat(6) { s.person(town.home, town) { slot -> need(slot, Need.HUNGER, 60f) } }
        Village(s).days(1)
        assertTrue((0 until 6).all { s.humans.doing[it].toInt() == day(Instinct.EAT) })
        // Several tiles of 15 are within 3 of each of them, so each finds 2,4 food for all together
        assertEquals(6 * 60f - 6 * 2.4f * 14, (0 until 6).sumOf { s.hunger(it).toDouble() }.toFloat(), 1f)
    }

    @Test
    fun `finders eat what the dead have left`() {
        val (s, town) = fed(food = 0f) { hungry(it, 50f) }
        s.world.carrion[s.tile(17, 15)] = 40
        val v = Village(s)
        v.days(1)
        assertEquals(35, s.world.carrion[s.tile(17, 15)].toInt())
        assertEquals(50f - 42f, s.hunger(0), 1e-3f)
        assertEquals(2f, town.food, 1e-3f)
    }

    @Test
    fun `an infant costs its mother 0,3 food`() {
        val (s, town) = fed(food = 100f) { town ->
            val mother = hungry(town, 14f)
            hungry(town, 14f, years = 1f).also { humans.mother[it] = humans.id[mother] }
        }
        Village(s).days(1)
        assertEquals(0f, s.hunger(0), 1e-3f)
        assertEquals(0f, s.hunger(1), 1e-3f)
        assertEquals(98.7f, town.food, 1e-3f)
    }

    @Test
    fun `half the infants live through a year that another woman feeds`() {
        val (s, _) = fed(food = 1e6f) { town ->
            repeat(100) { hungry(town, 0f) }
            repeat(1000) { hungry(town, 14f, years = 1f) }
        }
        val infants = 100 until 1100
        val v = Village(s)
        v.days(1)
        assertTrue(infants.all { s.hunger(it) == 0f })
        val starved = infants.count { s.humans.health[it] <= 0f }
        assertTrue(starved in 0..8, "about 2 a day, not $starved")
        repeat(364) {
            for (slot in infants) {
                s.humans.need(slot, Need.HUNGER, 14f)
                s.humans.age(slot, 1f, s.tick)
            }
            for (slot in 0 until 100) s.humans.age(slot, 20f, s.tick)
            v.days(1)
        }
        val dead = infants.count { s.humans.health[it] <= 0f }
        assertTrue(dead in 440..560, "about 500, not $dead")
        assertEquals(dead, infants.count { s.humans.harm[it * DeathCause.entries.size + DeathCause.HUNGER.ordinal] > 0f })
    }

    @Test
    fun `without a woman nobody feeds an infant`() {
        val (s, _) = fed(food = 100f) { town ->
            hungry(town, 0f).also { humans.sex[it] = Sex.M.ordinal.toByte() }
            hungry(town, 14f, years = 1f)
        }
        Village(s).days(1)
        assertEquals(14f, s.hunger(1))
    }

    @Test
    fun `those off the world eat 3 food a day from the store`() {
        val (s, town) = fed(food = 100f) { hungry(it, 14f) }
        s.humans.awayUntil[0] = 50
        Village(s).days(1)
        assertEquals(97f, town.food, 1e-3f)
        assertEquals(0f, s.hunger(0), 1e-3f)
        assertEquals(-1, s.humans.doing[0].toInt())
    }

    @Test
    fun `an infant is carried along`() {
        val s = peopleState(64)
        val mother = s.person(s.tile(10, 10))
        val child = s.person(s.tile(10, 10)) {
            age(it, 1f)
            this.mother[it] = id[mother]
        }
        s.tick = 1
        s.humans.busy(mother, Purpose.TRAVEL, target = s.tile(30, 10))
        val v = Village(s)
        v.days(1)
        assertEquals(s.tile(14, 10), s.humans.tile[mother])
        assertEquals(s.tile(14, 10), s.humans.tile[child])
        assertEquals(setOf(mother, child), v.parts.looked.toSet())
    }
}
