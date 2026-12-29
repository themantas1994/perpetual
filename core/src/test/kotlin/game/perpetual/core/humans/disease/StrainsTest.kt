package game.perpetual.core.humans

import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Stream
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrainsTest {
    @Test
    fun `a new strain takes the first free slot and stays within the ranges of 4-13`() {
        val s = makeState()
        val rng = createRng(1, Stream.DISEASE)
        repeat(500) { run ->
            s.tick = run
            val slot = startStrain(s, rng)
            assertEquals(0, slot)
            val strain = s.strains[slot]!!
            assertEquals(slot, strain.slot)
            assertEquals(run, strain.bornTick)
            assertTrue(strain.name.isNotBlank())
            assertTrue(strain.spread in 0.02f..0.4f, "spread ${strain.spread}")
            assertTrue(strain.lethality in 0.001f..0.3f, "lethality ${strain.lethality}")
            assertTrue(strain.days in 5..60, "days ${strain.days}")
            assertTrue(strain.immunityDays in 365..36_500, "immunity ${strain.immunityDays}")
            s.strains[slot] = null
        }
    }

    @Test
    fun `the route asked for is kept and every route turns up without one`() {
        val s = makeState()
        val rng = createRng(1, Stream.DISEASE)
        assertEquals(Route.WATER, s.strains[startStrain(s, rng, Route.WATER)]!!.route)
        s.strains.fill(null)
        val seen = HashSet<Route>()
        repeat(200) {
            seen += s.strains[startStrain(s, rng)]!!.route
            s.strains.fill(null)
        }
        assertEquals(Route.entries.toSet(), seen)
    }

    @Test
    fun `at most 8 strains live at once and their names differ`() {
        val s = makeState()
        val rng = createRng(1, Stream.DISEASE)
        repeat(8) { assertEquals(it, startStrain(s, rng)) }
        assertEquals(-1, startStrain(s, rng))
        assertEquals(8, s.strains.map { it!!.name }.toSet().size)
    }

    @Test
    fun `a new strain finds nobody immune from the strain that had its slot`() {
        val s = makeState()
        val slot = s.humans.slotOf(s.makeHuman())
        s.humans.immuneUntil[slot * 8] = 10_000
        assertEquals(0, startStrain(s, createRng(1, Stream.DISEASE)))
        assertEquals(0, s.humans.immuneUntil[slot * 8])
    }

    @Test
    fun `the sick and the immune cannot be infected`() {
        val s = makeState()
        s.addStrain(0)
        s.addStrain(1)
        val slot = s.humans.slotOf(s.makeHuman { treated[it] = 3f })
        assertTrue(infect(s, slot, 0))
        assertEquals(0, s.humans.infection[slot].toInt())
        assertEquals(0, s.humans.infectionDays[slot].toInt())
        assertEquals(0f, s.humans.treated[slot])
        assertFalse(infect(s, slot, 1), "already sick")

        val other = s.humans.slotOf(s.makeHuman { immuneUntil[it * 8 + 1] = 5 })
        s.tick = 4
        assertFalse(infect(s, other, 1), "immune before tick 5")
        s.tick = 5
        assertTrue(infect(s, other, 1))
    }

    @Test
    fun `nobody catches a strain that does not exist`() {
        val s = makeState()
        val slot = s.humans.slotOf(s.makeHuman())
        assertFalse(infect(s, slot, 3))
        assertFalse(infect(s, slot, -1))
        assertEquals(-1, s.humans.infection[slot].toInt())
        assertNull(s.strains[3])
        assertNotNull(s.addStrain(3))
    }
}
