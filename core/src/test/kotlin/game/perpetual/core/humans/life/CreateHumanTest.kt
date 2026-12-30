package game.perpetual.core.humans

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CreateHumanTest {
    private val life = Life()
    private val s = life.s
    private val genes = Genes(FloatArray(8) { it / 10f }, FloatArray(6) { it / 7f }, 117f, floatArrayOf(3f, 8f, 3f, 4f, 5f))

    private fun create(s: SimState = this.s, calls: LifeCalls = life.calls, genes: Genes = this.genes, mother: Int = -1, father: Int = -1) =
        createHuman(s, 5, Sex.M, -3000, genes, mother, father, life.ctx, calls)

    @Test
    fun `a new person takes one reserved place and gets their genes, a name and a mind`() {
        assertTrue(PopulationCap.tryReserve(s, 2))
        val next = s.nextId
        val id = create()
        assertEquals(next, id)
        assertEquals(next + 1, s.nextId)
        assertEquals(1, s.unborn)
        val h = s.humans
        val slot = s.slot(id)
        assertEquals(1, h.count)
        assertEquals(Sex.M.ordinal, h.sex[slot].toInt())
        assertEquals(5, h.tile[slot])
        assertEquals(-3000, h.bornTick[slot])
        assertEquals(100f, h.health[slot])
        assertEquals(117f, h.maxAgeYears[slot])
        assertEquals(genes.traits.toList(), h.traits.copyOfRange(slot * 8, slot * 8 + 8).toList())
        assertEquals(genes.looks.toList(), h.looks.copyOfRange(slot * 6, slot * 6 + 6).toList())
        assertEquals(genes.tolerance.toList(), h.tolerance.copyOfRange(slot * 5, slot * 5 + 5).toList())
        assertEquals("Kid1", h.name[slot])
        assertEquals(-1, h.settlement[slot])
        assertEquals(-1, h.soul[slot])
        assertEquals(-1, h.dueTick[slot])
        val mind = s.minds.getValue(id)
        assertTrue(mind.memories.isEmpty() && mind.bonds.isEmpty() && mind.languages.isEmpty())
        // No one has been born by this alone
        assertTrue(s.events.isEmpty())
    }

    @Test
    fun `without a reservation there is no new person`() {
        assertThrows(IllegalStateException::class.java) { create() }
    }

    @Test
    fun `two people never have the same genes`() {
        assertTrue(PopulationCap.tryReserve(s, 3))
        val a = create()
        val b = create()
        val c = create(mother = a)
        fun all(id: Int) = s.humans.traits.copyOfRange(s.slot(id) * 8, s.slot(id) * 8 + 8).toList() +
            s.humans.looks.copyOfRange(s.slot(id) * 6, s.slot(id) * 6 + 6).toList() + s.humans.maxAgeYears[s.slot(id)]
        assertFalse(all(a) == all(b))
        assertFalse(all(a) == all(c))
        assertFalse(all(b) == all(c))
    }

    @Test
    fun `the given name of a living parent is offered for a taken name`() {
        val asked = ArrayList<String?>()
        val calls = object : TestCalls() {
            override fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String {
                asked += parent
                assertTrue(taken("Ireka of Bana"))
                assertFalse(taken("Ireka"))
                return "Name${asked.size}"
            }
        }
        assertTrue(PopulationCap.tryReserve(s, 3))
        val mother = s.person()
        s.humans.name[s.slot(mother)] = "Ireka of Bana"
        val father = s.person(sex = Sex.M)
        s.humans.name[s.slot(father)] = "Tamu 2"
        create(calls = calls, mother = mother, father = father)
        create(calls = calls, mother = -1, father = father)
        create(calls = calls, mother = 999, father = -1)
        assertEquals(listOf("Ireka", "Tamu", null), asked)
    }

    @Test
    fun `T-HUM-5 the conception factor tapers from 8,000 to 10,000`() {
        assertEquals(1f, conceptionFactor(0))
        assertEquals(1f, conceptionFactor(8_000))
        assertEquals(0.5f, conceptionFactor(9_000))
        assertEquals(0f, conceptionFactor(Limits.MAX_HUMANS))
        assertEquals(0f, conceptionFactor(10_001))
    }

    @Test
    fun `places are given up to 10,000 living and unborn together`() {
        s.unborn = 9_990
        repeat(9) { s.person() }
        assertFalse(PopulationCap.tryReserve(s, 2))
        assertEquals(9_990, s.unborn)
        assertTrue(PopulationCap.tryReserve(s, 1))
        assertFalse(PopulationCap.tryReserve(s, 1))
        assertEquals(9_991, s.unborn)
    }
}
