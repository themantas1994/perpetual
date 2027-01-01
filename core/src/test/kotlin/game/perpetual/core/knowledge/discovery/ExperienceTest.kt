package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The counters of the 30-day check (spec 5.4). */
class ExperienceTest {
    private fun SimState.people(many: Int, tile: Int, settlement: Int = -1, ageYears: Int = 20) = repeat(many) {
        makeHuman { slot ->
            this.tile[slot] = tile
            this.settlement[slot] = settlement
            bornTick[slot] = tick - ageYears * 365
        }
    }

    private fun SimState.of(counter: Counter, slot: Int = 0): Int = humans.experience[slot * 10 + counter.ordinal].toInt()

    /** One check of the person in slot 0. */
    private fun after(patch: SimState.() -> Unit): SimState = makeState(side = 32) {
        tick = 30_000
        patch()
        check(DiscoverySystem(Answers()), makeContext(state = this))
    }

    @Test
    fun `a month in a settlement of 4, or in a block with 3 others, counts as living in a group`() {
        fun lived(patch: SimState.() -> Unit) = after(patch).of(Counter.GROUP_YEARS)
        fun SimState.settled(many: Int) = addSettlement(0).id.let { id -> repeat(many) { people(1, tile = it * 8, settlement = id) } }
        assertEquals(30, lived { settled(4) })
        assertEquals(0, lived { settled(3) })
        assertEquals(30, lived { people(4, tile(9, 9)) })
        assertEquals(0, lived { people(3, tile(9, 9)) })
        val dead = after {
            people(4, tile(9, 9))
            humans.health[3] = 0f
        }
        assertEquals(0, dead.of(Counter.GROUP_YEARS))
    }

    @Test
    fun `crowded living needs 60 people in the block`() {
        fun lived(many: Int, elsewhere: Int = 0) = after {
            people(many, tile(9, 9))
            people(elsewhere, tile(16, 9))
        }.of(Counter.CROWDED_LIVING)
        assertEquals(30, lived(60))
        assertEquals(0, lived(59, elsewhere = 60))
    }

    @Test
    fun `a store counts with food for 5 days for each member, children by their portion`() {
        fun kept(food: Float, patch: SimState.() -> Unit = {}) = after {
            val town = addSettlement(0)
            town.stock[Good.FOOD.ordinal] = food
            people(2, 0, town.id)
            people(1, 0, town.id, ageYears = 6)
            patch()
        }.of(Counter.STORES_KEPT)
        // 2 adults and a child of 6, who eats 0.7
        assertEquals(1, kept(13.51f))
        assertEquals(0, kept(13.49f))
        assertEquals(0, kept(99f) { humans.settlement[0] = -1 })
    }

    @Test
    fun `a debt counts from the age of 6`() {
        fun owed(age: Int, debt: Float) = after {
            people(1, 0, ageYears = age)
            humans.foodDebt[0] = debt
        }.of(Counter.DEBTS_HELD)
        assertEquals(1, owed(6, 0.1f))
        assertEquals(0, owed(5, 9f))
        assertEquals(0, owed(20, 0f))
    }

    @Test
    fun `people of other settlements in the block are strangers, once`() {
        val s = makeState(side = 32) {
            tick = 30_000
            val towns = List(3) { addSettlement(it) }
            people(2, tile(9, 9), towns[1].id)
            people(3, tile(10, 10), towns[0].id)
            people(2, tile(15, 15), towns[2].id)
            people(1, tile(10, 10))
            people(4, tile(16, 9), towns[2].id)
        }
        val ctx = makeContext(state = s)
        val system = DiscoverySystem(Answers())
        s.check(system, ctx, times = 3)
        assertEquals(5, s.of(Counter.STRANGERS_MET))
        // Only the first person has had a turn, and those they met have met them
        assertEquals(listOf(0, 1, 1, 1, 1, 1, 0, 0), (1..8).map { s.of(Counter.STRANGERS_MET, it) })
    }

    @Test
    fun `a counter stops at 32,767`() {
        val s = after {
            people(4, 0)
            humans.experience[Counter.GROUP_YEARS.ordinal] = 32_760
        }
        assertEquals(32_767, s.of(Counter.GROUP_YEARS))
    }

    @Test
    fun `the check is every 30th day, from the age of 2, for those who are alive and here`() {
        fun checks(patch: SimState.() -> Unit): Int {
            val s = makeState {
                tick = 30_000
                people(4, 0)
                patch()
            }
            val system = DiscoverySystem(Answers())
            val ctx = makeContext(state = s)
            repeat(90) {
                system.update(s, ctx)
                s.tick++
            }
            return s.of(Counter.GROUP_YEARS, 3) / 30
        }
        assertEquals(3, checks {})
        assertEquals(0, checks { humans.health[3] = 0f })
        assertEquals(0, checks { humans.awayUntil[3] = 40_000 })
        // Their turns are on days 3, 33 and 63, and they turn 2 on day 33
        assertEquals(2, checks { humans.bornTick[3] = 30_000 + 33 - 730 })
    }
}
