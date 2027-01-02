package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What people do for food (spec 4.5): what brings the most of it, gathering included. */
class FoodChoiceTest {
    private val hunting = day("hunt")
    private val gathering = day(Instinct.EAT)

    /** What a hunter does in a town with [food] in store, amid grain that gives 2,4 food a day, when hunting [brings] so much. */
    private fun does(food: Float, brings: Pair<Float, Float>): Int {
        val (s, village) = hunters(1, food, brings)
        village.days(1)
        return s.humans.doing[0].toInt()
    }

    private fun hunters(count: Int, food: Float, brings: Pair<Float, Float>): Pair<SimState, Village> {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val grain = s.addPlant(edible = 8f)
        for (y in 13..16) for (x in 13..19) s.grow(grain, s.tile(x, y), 90)
        val town = s.contentTown(s.tile(16, 16), food)
        repeat(count) {
            s.person(town.home, town) { slot ->
                learnTo(slot, "hunt")
                home[slot] = town.home
                trait(slot, Trait.CURIOSITY, 0f)
            }
        }
        val ctx = s.mapContext()
        ResourceTag.entries.forEach { ctx.fake.resources.distances[it] = 1 }
        return s to Village(s, Mode.HARVEST_ANIMAL to FakeRule(brings = brings), ctx = MapContext(ctx.fake, ctx.fake.resources))
    }

    @Test
    fun `they hunt only if that is expected to bring more than gathering`() {
        assertEquals(gathering, does(food = 0f, brings = 2.3f to 0f))
        assertEquals(hunting, does(food = 0f, brings = 2.5f to 0f))
    }

    @Test
    fun `what work brings later counts only with food for 3 days in store`() {
        assertEquals(gathering, does(food = 2.9f, brings = 0f to 9f))
        assertEquals(hunting, does(food = 3.1f, brings = 0f to 9f))
    }

    @Test
    fun `with food in store one plan in five is for the practice of what they know`() {
        fun hunters(food: Float): Float {
            val (s, village) = hunters(100, food * 100, 0.1f to 0f)
            village.days(1)
            return s.humans.doing.take(100).count { it.toInt() == hunting } / 100f
        }
        // What the first of them bring home that day is not enough for 3 days yet
        assertEquals(0f, hunters(food = 0.2f))
        assertTrue(hunters(food = 4f) in 0.1f..0.3f, "${hunters(food = 4f)}")
    }

    @Test
    fun `where nothing can be gathered they do what they can`() {
        val (s, village) = hunters(1, 0f, 0f to 0f)
        s.plants.fill(0)
        village.days(1)
        assertEquals(hunting, s.humans.doing[0].toInt())
    }

    @Test
    fun `a band on the way to its new home eats of the store that it takes along`() {
        val s = peopleState(64)
        s.flow(s.addBody(), s.tile(10, 21))
        val town = s.contentTown(s.tile(50, 20), food = 30f)
        val walker = s.person(s.tile(10, 20), town) { need(it, Need.HUNGER, 42f) }
        val forager = s.person(s.tile(10, 20), town) { need(it, Need.HUNGER, 42f) }
        s.tick = 2
        s.humans.busy(walker, Purpose.TRAVEL, target = town.home)
        s.humans.busy(forager, Purpose.HEALTH, target = s.tile(10, 20))
        Village(s).days(1)
        assertEquals(0f, s.humans.need(walker, Need.HUNGER), 1e-3f)
        assertEquals(42f, s.humans.need(forager, Need.HUNGER), 1e-3f)
        assertEquals(27f, town.stock[Good.FOOD.ordinal], 1e-3f)
    }

    @Test
    fun `whoever is at the shelter there is has time to make something`() {
        val s = peopleState { setAir { copy(warmth = 7f) } }
        val town = s.town(s.tile(16, 16), food = 10_000f)
        s.person(town.home, town) {
            learnTo(it, "cut")
            trait(it, Trait.CURIOSITY, 0f)
        }
        val ctx = s.mapContext().fake
        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        Village(s, Mode.CRAFT to FakeRule(), ctx = ctx).days(1)
        assertEquals(day("cut"), s.humans.doing[0].toInt())
    }
}
