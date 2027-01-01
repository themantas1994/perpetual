package game.perpetual.core.humans

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What being sick does to one person (spec 4.13). */
class CourseTest {
    private fun SimState.harm(slot: Int, cause: DeathCause) = humans.harm[slot * DeathCause.entries.size + cause.ordinal]

    private fun oneSick(days: Int = 10, lethality: Float = 0.3f): Pair<SimState, Int> {
        val s = makeState()
        s.addStrain(days = days, lethality = lethality, spread = 0.02f)
        val slot = s.addMembers(s.addTown(), 1).single()
        infect(s, slot, 0)
        return s to slot
    }

    @Test
    fun `the sick lose 1 health a day and recover after the days of the strain, immune`() {
        val (s, slot) = oneSick(days = 5)
        val ctx = ScriptContext(s, ScriptRng())
        for (day in 1..5) {
            s.tick = day
            DiseaseSystem().update(s, ctx)
            assertEquals(100f - day, s.humans.health[slot], "day $day")
        }
        assertEquals(5f, s.harm(slot, DeathCause.DISEASE))
        assertEquals(-1, s.humans.infection[slot].toInt())
        assertEquals(0, s.humans.infectionDays[slot].toInt())
        assertEquals(0f, s.humans.treated[slot])
    }

    @Test
    fun `immunity lasts as long as the strain says`() {
        val s = makeState()
        s.addStrain(days = 5, immunityDays = 400)
        // A second carrier keeps the strain alive, so that its immunity is not cleared
        val town = s.addTown()
        val slot = s.addMembers(town, 1).single()
        val carrier = s.addMembers(s.addTown(901, home = 0), 1).single()
        infect(s, slot, 0)
        infect(s, carrier, 0)
        val ctx = ScriptContext(s, ScriptRng())
        for (day in 1..5) {
            s.tick = day
            s.humans.infectionDays[carrier] = 0
            DiseaseSystem().update(s, ctx)
        }
        assertEquals(5 + 400, s.humans.immuneUntil[slot * 8])
        assertEquals(false, infect(s, slot, 0))
        s.tick = 5 + 400
        assertEquals(true, infect(s, slot, 0))
    }

    @Test
    fun `the daily chance of death is the lethality over the days, by endurance, treatment and age`() {
        val (s, slot) = oneSick(days = 10, lethality = 0.2f)
        val rng = ScriptRng()
        fun asked(): Float {
            rng.asked.clear()
            s.humans.infectionDays[slot] = 0
            DiseaseSystem().update(s, ScriptContext(s, rng))
            return rng.asked.first()
        }
        s.humans.traits[slot * 8 + 1] = 0f
        assertEquals(0.2f / 10 * 1.3f, asked(), 1e-7f)
        s.humans.traits[slot * 8 + 1] = 1f
        assertEquals(0.2f / 10 * 0.7f, asked(), 1e-7f)
        s.humans.treated[slot] = 10f
        assertEquals(0.2f / 10 * 0.7f / 4f, asked(), 1e-7f)
        s.humans.bornTick[slot] = s.tick - 4 * 365
        assertEquals(0.2f / 10 * 0.7f / 4f * 3, asked(), 1e-7f)
        s.humans.bornTick[slot] = s.tick - 5 * 365
        assertEquals(0.2f / 10 * 0.7f / 4f, asked(), 1e-7f)
    }

    @Test
    fun `death by disease is a sudden harm that leaves disease as the cause`() {
        val (s, slot) = oneSick()
        s.humans.harm[slot * DeathCause.entries.size + DeathCause.THIRST.ordinal] = 90f
        DiseaseSystem().update(s, ScriptContext(s, ScriptRng { true }))
        assertEquals(0f, s.humans.health[slot])
        val worst = DeathCause.entries.maxBy { s.harm(slot, it) }
        assertEquals(DeathCause.DISEASE, worst)
    }

    @Test
    fun `air poison above 1 gives lung illness at once, which is not caught from others`() {
        val s = makeState()
        val slots = s.addMembers(s.addTown(), 2)
        s.humans.awayUntil[slots[1]] = 100
        val rng = ScriptRng { it > 0.0019f && it < 0.0021f }
        s.world.air = s.world.air.run { game.perpetual.core.contracts.Air(oxygen, carbonDioxide, 1f, warmth, rain) }
        DiseaseSystem().update(s, ScriptContext(s, ScriptRng { false }))
        assertEquals(100f, s.humans.health[slots[0]])

        s.world.air = s.world.air.run { game.perpetual.core.contracts.Air(oxygen, carbonDioxide, 3f, warmth, rain) }
        DiseaseSystem().update(s, ScriptContext(s, rng))
        assertEquals(0.002f, rng.asked.first(), 1e-7f)
        assertEquals(90f, s.humans.health[slots[0]])
        assertEquals(10f, s.harm(slots[0], DeathCause.POISON))
        assertEquals(-1, s.humans.infection[slots[0]].toInt())
        assertEquals(100f, s.humans.health[slots[1]], "off the world")
    }
}
