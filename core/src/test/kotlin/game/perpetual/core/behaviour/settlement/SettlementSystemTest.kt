package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The daily upkeep of a settlement (spec 4.4, 4.8, 5.3). */
class SettlementSystemTest {
    /** A settlement of [people] beside water, so that it stays where it is. */
    private fun place(people: Int = 4, food: Float = 0f, patch: SimState.(Settlement) -> Unit = {}): Pair<Towns, Settlement> {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        val town = s.town(s.tile(16, 16), food)
        repeat(people) { s.person(town.home, town) }
        s.patch(town)
        return Towns(s) to town
    }

    @Test
    fun `help gathered today works from tomorrow, once a day`() {
        val (towns, town) = place()
        town.raise(Aid.MACHINES, 5f)
        assertEquals(0f, town.aid[Aid.MACHINES.ordinal])
        towns.days(1)
        assertEquals(5f, town.aid[Aid.MACHINES.ordinal])
        towns.days(1)
        assertEquals(0f, town.aid[Aid.MACHINES.ordinal])
        assertEquals("settlements", towns.system.name)
    }

    @Test
    fun `food loses 8 in 100 a day, treated food as little as it was treated for`() {
        val (towns, town) = place(food = 100f)
        towns.days(1)
        assertEquals(92f, town.stock[Good.FOOD.ordinal], 1e-3f)
        assertEquals(8f, town.spoiledFood, 1e-3f)
        towns.days(1)
        assertEquals(92f * 0.92f, town.stock[Good.FOOD.ordinal], 1e-3f)
        assertEquals(8f * 29 / 30 + 92f * 0.08f, town.spoiledFood, 1e-3f)

        val (dry, kept) = place(food = 100f) {
            it.keptFood = 60f
            it.keptRate = 0.02f
        }
        dry.days(1)
        assertEquals(100f - 40 * 0.08f - 60 * 0.02f, kept.stock[Good.FOOD.ordinal], 1e-3f)
        assertEquals(60f * 0.98f, kept.keptFood, 1e-3f)
    }

    @Test
    fun `no more food is treated than there is`() {
        val (towns, town) = place(food = 10f) {
            it.keptFood = 60f
            it.keptRate = 0.02f
        }
        towns.days(1)
        assertEquals(9.8f, town.stock[Good.FOOD.ordinal], 1e-3f)
        assertEquals(9.8f, town.keptFood, 1e-3f)
    }

    @Test
    fun `spoiledFood is raised once a store has lost 1 or more`() {
        val (little, _) = place(food = 5f)
        little.days(1)
        assertEquals(0, little.raised(Phenomenon.SPOILED_FOOD).size)
        val (much, town) = place(food = 12.6f)
        much.days(1)
        assertEquals(listOf(town.home), much.raised(Phenomenon.SPOILED_FOOD))
    }

    @Test
    fun `fermentedFood is raised 1 day in 100 where food was held for 5 days in the warm`() {
        fun raised(food: Float, warmth: Float, days: Int): Int {
            val (towns, town) = place { setAir { copy(warmth = warmth) } }
            // The middle of the map has half the latitude more
            towns.days(days) { town.stock[Good.FOOD.ordinal] = food }
            return towns.raised(Phenomenon.FERMENTED_FOOD).size
        }
        val many = raised(food = 20f, warmth = 9f, days = 5000)
        assertTrue(many in 30..70, "about 50, not $many")
        assertEquals(0, raised(food = 0f, warmth = 9f, days = 1000))
        assertEquals(0, raised(food = 20f, warmth = 3f, days = 1000))
        assertEquals(0, raised(food = 20f, warmth = 9f, days = 5), "the fifth day ends the wait")
    }

    @Test
    fun `food days count without a break`() {
        val (towns, town) = place(food = 50f)
        towns.days(3)
        assertEquals(3, town.foodDays)
        town.stock[Good.FOOD.ordinal] = 0f
        towns.days(1)
        assertEquals(0, town.foodDays)
    }

    @Test
    fun `tools wear 0,2 in 100 a day and set the tool level by the adults`() {
        val (towns, town) = place(people = 4) {
            it.stock[Good.TOOLS.ordinal] = 4f
            person(it.home, it) { slot -> age(slot, 10f) }
        }
        towns.days(1)
        val tools = 4f * 0.998f
        assertEquals(tools, town.stock[Good.TOOLS.ordinal], 1e-4f)
        assertEquals((4 * StrictMath.log10(1.0 + 10 * tools / 4)).toFloat(), town.toolLevel, 1e-4f)
        town.stock[Good.TOOLS.ordinal] = 1e6f
        towns.days(1)
        assertEquals(10f, town.toolLevel)
    }

    @Test
    fun `a hearth burns 0,2 wood a day and goes out without fuel, air or anyone who can tend it`() {
        fun lit(patch: SimState.(Settlement) -> Unit): Pair<Boolean, Float> {
            val (_, town) = place { town ->
                grow(addPlant(woody = 9f), tile(18, 16), 60)
                town.hearthLit = true
                town.stock[Good.WOOD.ordinal] = 3f
                humans.learnTo(0, "tendFire")
                patch(town)
            }.also { it.first.days(1) }
            return town.hearthLit to town.stock[Good.WOOD.ordinal]
        }
        assertEquals(true to 2.8f, lit { })
        assertEquals(true to 0f, lit { it.stock[Good.WOOD.ordinal] = 0f }, "they gather it")
        assertTrue(
            !lit {
                it.stock[Good.WOOD.ordinal] = 0f
                plants.fill(0)
            }.first,
        )
        assertTrue(!lit { setAir { copy(oxygen = 4.9f) } }.first)
        assertTrue(!lit { world.floodDays[it.home] = 3 }.first)
        assertTrue(!lit { humans.known.fill(0) }.first)
    }

    /** The days on which something is done to a field in the north and one in the south. */
    private fun year(tended: Int, each: (SimState, TileIndex, TileIndex) -> Unit) {
        val s = peopleState()
        val north = s.tile(5, 15)
        val south = s.tile(5, 16)
        for (t in listOf(north, south)) {
            s.build(SiteType.FIELD, t)
            s.world.tended[t] = tended.toShort()
            s.world.fatigue[t] = 90
        }
        Towns(s).days(YEAR) { each(it, north, south) }
    }

    @Test
    fun `a crop that was not harvested by the last day of the window is lost`() {
        year(tended = 200) { s, north, south ->
            assertEquals(if (s.tick >= 269) 0 else 200, s.world.tended[north].toInt(), "north, day ${s.tick}")
            assertEquals(if (s.tick >= 87) 0 else 200, s.world.tended[south].toInt(), "south, day ${s.tick}")
        }
    }

    @Test
    fun `a field without work since the last window rests on the day before the next`() {
        year(tended = 0) { s, north, south ->
            assertEquals(if (s.tick >= 239) 70 else 90, s.world.fatigue[north].toInt(), "north, day ${s.tick}")
            assertEquals(if (s.tick >= 57) 70 else 90, s.world.fatigue[south].toInt(), "south, day ${s.tick}")
        }
        year(tended = 1) { s, north, south ->
            // The crop of the south is lost on day 87; its rest would come only in the next year
            assertEquals(90, s.world.fatigue[north].toInt())
            assertEquals(90, s.world.fatigue[south].toInt())
        }
    }

    @Test
    fun `homes and walls lose 0,02 a day, three times that beside acid water`() {
        val s = peopleState(64)
        val acid = s.addBody(acid = 4f)
        val types = listOf(SiteType.HUT, SiteType.TOWER, SiteType.WALL)
        for (i in 0 until 600) s.build(types[i % 3], s.tile(i % 60, i / 60))
        s.flow(acid, *IntArray(60) { s.tile(it, 21) })
        for (i in 0 until 60) s.build(types[i % 3], s.tile(i, 20))
        s.build(SiteType.STORE, s.tile(0, 40))
        Towns(s).days(500)
        val dry = (0 until 600).map { 100 - s.world.siteCondition[s.tile(it % 60, it / 60)] }.average()
        val wet = (0 until 60).map { 100 - s.world.siteCondition[s.tile(it, 20)] }.average()
        assertEquals(10.0, dry, 0.6)
        assertEquals(30.0, wet, 3.0)
        assertEquals(100, s.world.siteCondition[s.tile(0, 40)].toInt())
    }

    @Test
    fun `a home that has worn away is gone`() {
        val s = peopleState()
        s.build(SiteType.HUT, 40, condition = 1)
        Towns(s).days(1000)
        assertEquals(0, s.world.siteType[40].toInt())
        assertEquals(0, s.world.siteLevel[40].toInt())
    }

    @Test
    fun `finished jobs and those of settlements that are gone are removed`() {
        val (towns, town) = place()
        towns.s.jobs += Job(1, 0, town.id, 0f)
        towns.s.jobs += Job(2, 0, town.id, 0.5f)
        towns.s.jobs += Job(3, 0, 999, 5f)
        towns.days(1)
        assertEquals(listOf(2), towns.s.jobs.map { it.tile })
    }

    @Test
    fun `each home takes as many as it has beds, the best homes first`() {
        val beds = mapOf(
            SiteType.HUT to 6,
            SiteType.HOUSE to 10,
            SiteType.STONE_HOUSE to 12,
            SiteType.CONCRETE_HOUSE to 30,
            SiteType.TOWER to 200,
        )
        for ((type, count) in beds) {
            val (towns, _) = place(people = 250) { build(type, tile(18, 16)) }
            towns.days(1)
            val h = towns.s.humans
            assertEquals(count, (0 until 250).count { h.home[it] == towns.s.tile(18, 16) }, "$type")
            assertEquals(250 - count, (0 until 250).count { h.home[it] == -1 })
        }
        val (towns, _) = place(people = 12) {
            build(SiteType.HUT, tile(17, 16))
            build(SiteType.STONE_HOUSE, tile(20, 16))
        }
        towns.days(1)
        assertTrue((0 until 12).all { towns.s.humans.home[it] == towns.s.tile(20, 16) })
    }

    @Test
    fun `people keep their home until it is gone or too small, and move when a better one has room`() {
        val (towns, town) = place(people = 5) { build(SiteType.HUT, tile(18, 16)) }
        val s = towns.s
        towns.days(1)
        assertTrue((0 until 5).all { s.humans.home[it] == s.tile(18, 16) })
        s.build(SiteType.HOUSE, s.tile(19, 16))
        towns.days(31)
        assertTrue((0 until 5).all { s.humans.home[it] == s.tile(19, 16) })
        s.world.siteType[s.tile(19, 16)] = 0
        towns.days(1)
        assertTrue((0 until 5).all { s.humans.home[it] == s.tile(18, 16) })
        s.build(SiteType.STORE, s.tile(18, 16))
        towns.days(1)
        assertTrue((0 until 5).all { s.humans.home[it] == -1 })
        assertEquals(town.id, s.humans.settlement[0])
    }

    @Test
    fun `small children sleep where their mother does`() {
        val (towns, town) = place(people = 0) {
            build(SiteType.HOUSE, tile(17, 16))
            build(SiteType.HOUSE, tile(18, 16))
        }
        val s = towns.s
        val families = List(5) {
            val mother = s.person(town.home, town)
            mother to List(3) {
                s.person(town.home, town) { slot ->
                    age(slot, 3f)
                    this.mother[slot] = id[mother]
                }
            }
        }
        towns.days(1)
        val whole = families.count { (mother, children) -> children.all { s.humans.home[it] == s.humans.home[mother] } }
        assertTrue(whole >= 4, "$whole of 5 families under one roof")
        assertTrue((0 until 20).all { s.humans.home[it] >= 0 })
    }

    @Test
    fun `the average of edible plants nearby follows over a year`() {
        val (towns, town) = place { meadow(50) }
        assertEquals(-1f, town.edibleAverage)
        towns.days(10)
        val first = town.edibleAverage
        assertTrue(first > 0)
        towns.s.plants.fill(25)
        towns.days(YEAR)
        assertTrue(town.edibleAverage in first * 0.5f..first, "${town.edibleAverage} between half and all of $first")
    }
}
