package game.perpetual.core.humans

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Epidemics start and end, strains die out, and immunity holds. */
class EpidemicTest {
    private fun SimState.day() = DiseaseSystem().update(this, ScriptContext(this, ScriptRng()))

    private fun town(members: Int, sick: Int): SimState {
        val s = makeState()
        s.addStrain(0, days = 60)
        s.addStrain(1, days = 60)
        val slots = s.addMembers(s.addTown(), members)
        // Strain 1 is the commonest
        for ((i, slot) in slots.take(sick).withIndex()) infect(s, slot, if (i < 2) 0 else 1)
        s.tick = 40
        return s
    }

    @Test
    fun `5 people and a tenth of the settlement sick is an epidemic`() {
        assertEquals(-1, town(40, 4).also { it.day() }.settlements[0].epidemicSince)
        assertEquals(-1, town(60, 5).also { it.day() }.settlements[0].epidemicSince)
        assertEquals(40, town(50, 5).also { it.day() }.settlements[0].epidemicSince)
        assertEquals(40, town(60, 6).also { it.day() }.settlements[0].epidemicSince)
    }

    @Test
    fun `its start is told once and it ends when fewer are sick`() {
        val s = town(40, 6)
        s.day()
        val event = s.events.single { it.kind == EventKind.EPIDEMIC }
        assertEquals(40, event.tick)
        assertEquals(-1, event.actor)
        assertEquals(900, event.other)
        assertEquals("Strain 1", event.tag)
        assertEquals("Town 900", event.otherName)
        assertEquals(s.settlements[0].home, event.tile)
        assertTrue(event.keep)

        s.tick = 41
        s.day()
        assertEquals(1, s.events.count { it.kind == EventKind.EPIDEMIC })
        assertEquals(40, s.settlements[0].epidemicSince)

        for (slot in 0 until s.humans.count) if (slot > 2) s.humans.infection[slot] = -1
        s.tick = 42
        s.day()
        assertEquals(-1, s.settlements[0].epidemicSince)
    }

    @Test
    fun `a strain nobody carries is removed and its immunity cleared for all`() {
        val s = makeState()
        s.addStrain(2, days = 5)
        s.addStrain(3, days = 60)
        val slots = s.addMembers(s.addTown(), 3)
        infect(s, slots[0], 2)
        infect(s, slots[1], 3)
        for (day in 1..4) {
            s.tick = day
            s.day()
        }
        assertNotNull(s.strains[2])
        s.humans.immuneUntil[slots[2] * 8 + 3] = 900
        s.tick = 5
        s.day()
        assertNull(s.strains[2])
        assertNotNull(s.strains[3])
        for (slot in slots) assertEquals(0, s.humans.immuneUntil[slot * 8 + 2])
        assertEquals(900, s.humans.immuneUntil[slots[2] * 8 + 3])
    }

    @Test
    fun `an epidemic starts, runs through the settlement and ends, and nobody catches it twice`() {
        val s = makeState()
        s.addStrain(0, spread = 0.2f, lethality = 0.001f, days = 20, immunityDays = 3_650)
        val slots = s.addMembers(s.addTown(), 60)
        infect(s, slots[0], 0)
        val ctx = makeContext(state = s)
        val system = DiseaseSystem()
        val times = IntArray(60) { if (it == 0) 1 else 0 }
        val first = s.strains[0]
        var started = -1
        var ended = -1
        var most = 0
        for (day in 1..400) {
            s.tick = day
            val before = IntArray(60) { s.humans.infection[it].toInt() }
            system.update(s, ctx)
            // Only the first strain is followed: any other that turns up is taken away again
            for (i in s.strains.indices) {
                if (s.strains[i] === first) continue
                s.strains[i] = null
                for (slot in 0 until 60) if (s.humans.infection[slot].toInt() == i) s.humans.infection[slot] = -1
            }
            for (slot in 0 until 60) if (before[slot] < 0 && s.humans.infection[slot] >= 0) times[slot]++
            most = maxOf(most, s.sick())
            if (started < 0 && s.settlements[0].epidemicSince >= 0) started = day
            if (started >= 0 && ended < 0 && s.settlements[0].epidemicSince < 0) ended = day
        }
        assertTrue(started > 0, "no epidemic; at most $most sick")
        assertTrue(ended > started, "epidemic did not end")
        assertTrue(times.all { it <= 1 }, "somebody caught it twice: ${times.toList()}")
        assertTrue(times.sum() > 30, "it reached only ${times.sum()}")
        assertNull(s.strains[0])
        assertEquals(0, s.sick())
    }

    @Test
    fun `the same seed gives the same course`() {
        fun run(): LongArray {
            val s = makeState()
            val slots = s.addMembers(s.addTown(), 40)
            s.addStrain(0, lethality = 0.2f)
            infect(s, slots[0], 0)
            val ctx = makeContext(seed = 9, state = s)
            return LongArray(100) { day ->
                s.tick = day + 1
                DiseaseSystem().update(s, ctx)
                stateHash(s)
            }
        }
        assertArrayEquals(run(), run())
    }
}
