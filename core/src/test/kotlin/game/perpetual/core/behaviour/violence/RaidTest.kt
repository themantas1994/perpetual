package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The hungry raid those who have food (spec 4.14). */
class RaidTest {
    private val parts = FakeParts()

    /** A hungry settlement of [raiders] and one of [others] with 100 food, [apart] tiles away. */
    private fun SimState.both(raiders: Int = 3, others: Int = 3, apart: Int = 10) {
        val hungry = addTown(900, home = 0)
        val rich = addTown(901, home = apart)
        rich.stock[Good.FOOD.ordinal] = 100f
        for (slot in addMembers(hungry, raiders)) humans.needs[slot * 5 + Need.HUNGER.ordinal] = 80f
        addMembers(rich, others)
    }

    private fun state(patch: SimState.() -> Unit): SimState = makeState(side = 64, tree = violenceTree).apply {
        tick = 1
        patch()
    }

    private fun SimState.chances(): List<Float> {
        val rng = ScriptRng()
        ViolenceSystem(parts).update(this, ScriptContext(this, rng))
        return rng.asked
    }

    private fun SimState.raid(): ScriptContext {
        val ctx = ScriptContext(this, ScriptRng { true })
        ViolenceSystem(parts).update(this, ctx)
        return ctx
    }

    @Test
    fun `the chance is 1 percent a day times the average temper`() {
        assertEquals(listOf(0.005f), state { both() }.chances())
        val angry = state {
            both()
            trait(0, Trait.TEMPER.ordinal, 1f)
            trait(1, Trait.TEMPER.ordinal, 1f)
            trait(2, Trait.TEMPER.ordinal, 0.4f)
        }
        assertEquals(0.008f, angry.chances().single(), 1e-7f)
    }

    @Test
    fun `only the hungry raid, and only one with food, within 15 tiles, not trusted`() {
        assertEquals(1, state { both(apart = 15) }.chances().size)
        assertEquals(0, state { both(apart = 16) }.chances().size)
        assertEquals(
            0,
            state {
                both()
                settlements[1].stock[Good.FOOD.ordinal] = 0f
            }.chances().size,
        )
        assertEquals(
            0,
            state {
                both()
                for (slot in 0 until 3) humans.needs[slot * 5 + Need.HUNGER.ordinal] = 60f
            }.chances().size,
        )
        assertEquals(
            0,
            state {
                both()
                settlements[0].trust[901] = 20f
            }.chances().size,
        )
        assertEquals(
            1,
            state {
                both()
                settlements[0].trust[901] = 19f
            }.chances().size,
        )
    }

    @Test
    fun `guards and walls of the other settlement lower the chance with the same G as for animals`() {
        val guarded = state {
            both()
            settlements[1].aid[Aid.GUARD.ordinal] = 2f
        }
        assertEquals(0.005f / 1.6f, guarded.chances().single(), 1e-7f)
        val walled = state {
            both()
            settlements[1].aid[Aid.GUARD.ordinal] = 2f
            val wall = settlements[1].home + 5
            world.siteType[wall] = SiteType.WALL.ordinal.toByte()
            world.siteLevel[wall] = 5
        }
        assertEquals(0.005f / 2.5f, walled.chances().single(), 1e-7f)
        val far = state {
            both()
            val wall = settlements[1].home + 6
            world.siteType[wall] = SiteType.WALL.ordinal.toByte()
            world.siteLevel[wall] = 10
        }
        assertEquals(0.005f, far.chances().single(), 1e-7f)
    }

    @Test
    fun `raiders who are stronger take 30 percent of the food`() {
        val s = state {
            both(raiders = 4, others = 2)
            settlements[1].keptFood = 50f
        }
        val ctx = s.raid()
        assertEquals(70f, s.settlements[1].stock[Good.FOOD.ordinal], 1e-4f)
        assertEquals(30f, s.settlements[0].stock[Good.FOOD.ordinal], 1e-4f)
        assertEquals(35f, s.settlements[1].keptFood, 1e-4f)
        // Two pairs fought, at the home of the raided
        assertEquals(4, s.injuries().size)
        assertEquals(setOf(s.settlements[1].home), s.injuries().map { it.tile }.toSet())
        assertEquals(
            setOf(s.settlements[1].home to Phenomenon.VIOLENCE_SEEN.ordinal),
            ctx.signs.raised.toSet(),
        )
        assertEquals(1f, s.settlements[0].violenceRate)
        assertEquals(1f, s.settlements[1].violenceRate)
    }

    @Test
    fun `beaten raiders take nothing`() {
        val s = state { both(raiders = 2, others = 4) }
        s.raid()
        assertEquals(100f, s.settlements[1].stock[Good.FOOD.ordinal])
        assertEquals(0f, s.settlements[0].stock[Good.FOOD.ordinal])
    }

    @Test
    fun `at most 20 fight on a side, the strongest first`() {
        val s = state {
            both(raiders = 30, others = 25)
            // The five last of the raiders and the defenders are far weaker
            for (slot in 0 until 5) trait(slot, Trait.STRENGTH.ordinal, 0.1f)
        }
        s.raid()
        assertEquals(40, s.injuries().size)
        for (slot in 0 until 5) assertEquals(100f, s.humans.health[slot])
    }
}
