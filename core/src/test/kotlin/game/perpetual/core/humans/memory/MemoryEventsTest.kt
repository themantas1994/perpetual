package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.humans.bondBetween
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Each event kind in 13.4 turns into the memories of 4.15, with the weight and feeling of that row. */
class MemoryEventsTest {
    private fun SimState.kept(id: Int, kind: EventKind): List<Memory> = minds.getValue(id).memories.filter { it.kind == kind }

    /** Raises one event this tick and lets the memory system read it, as the tick does. */
    private fun SimState.emit(e: SimEvent) {
        events.clear()
        events += e
        runMemory(e.tick)
        events.clear()
    }

    @Test
    fun `a birth gives both parents a memory of their child, weight 90 and feeling +80`() {
        val state = makeState()
        val mother = state.person(Sex.F, tile = 10)
        val father = state.person(Sex.M, tile = 10)
        val child = state.person(Sex.F, tile = 10, ageYears = 0)
        state.humans.mother[state.slot(child)] = mother
        state.humans.father[state.slot(child)] = father
        state.emit(SimEvent(5, EventKind.BIRTH, actor = child, other = mother, tile = 10, actorName = "Ireka"))

        for (parent in listOf(mother, father)) {
            val m = state.kept(parent, EventKind.BIRTH).single()
            assertEquals(child, m.other)
            assertEquals(90f, m.weight)
            assertEquals(80.toByte(), m.feeling)
            assertEquals("Ireka", m.otherName)
        }
    }

    @Test
    fun `a birth makes parent and child bonds of 60, and nothing for a dead parent`() {
        val state = makeState()
        val mother = state.person(Sex.F)
        val father = state.person(Sex.M)
        val child = state.person(Sex.F, ageYears = 0)
        state.humans.mother[state.slot(child)] = mother
        state.humans.father[state.slot(child)] = father
        state.emit(SimEvent(5, EventKind.BIRTH, actor = child, other = mother))

        assertEquals(60f, bondBetween(state, mother, child))
        assertEquals(60f, bondBetween(state, child, mother))
        assertEquals(60f, bondBetween(state, father, child))
        assertEquals(60f, bondBetween(state, child, father))
        assertEquals(BondKind.CHILD, state.minds.getValue(mother).bonds.single { it.other == child }.kind)
        assertEquals(BondKind.PARENT, state.minds.getValue(child).bonds.single { it.other == mother }.kind)
    }

    @Test
    fun `a dead mother gives no memory and no bond, the father still gets both`() {
        val state = makeState()
        val father = state.person(Sex.M)
        val child = state.person(Sex.F, ageYears = 0)
        state.humans.father[state.slot(child)] = father
        state.emit(SimEvent(5, EventKind.BIRTH, actor = child, other = 999))

        assertEquals(1, state.kept(father, EventKind.BIRTH).size)
        assertEquals(60f, bondBetween(state, father, child))
    }

    @Test
    fun `a rebirth gives the child a memory with weight 100 and feeling 0`() {
        val state = makeState()
        val child = state.person(ageYears = 0)
        state.addSoul(900)
        state.emit(SimEvent(5, EventKind.REBIRTH, actor = child, other = 900, otherName = "Ona"))

        val m = state.kept(child, EventKind.REBIRTH).single()
        assertEquals(100f, m.weight)
        assertEquals(0.toByte(), m.feeling)
        assertEquals(900, m.other)
        assertEquals("Ona", m.otherName)
    }

    @Test
    fun `an injury gives the victim weight 50 and feeling -40, with the attacker's id and the cause`() {
        val state = makeState()
        val victim = state.person()
        val attacker = state.person(Sex.M)
        state.emit(SimEvent(5, EventKind.INJURY, actor = victim, other = attacker, tag = "VIOLENCE"))

        val m = state.kept(victim, EventKind.INJURY).single()
        assertEquals(50f, m.weight)
        assertEquals((-40).toByte(), m.feeling)
        assertEquals(attacker, m.other)
        assertEquals("VIOLENCE", m.tag)
        assertTrue(state.kept(attacker, EventKind.INJURY).isEmpty())
    }

    @Test
    fun `discovery, gift, first sight and journey have their weights and feelings`() {
        val state = makeState()
        val a = state.person()
        val b = state.person()
        val c = state.person()
        val d = state.person()
        state.emit(SimEvent(5, EventKind.DISCOVERY, actor = a, tag = "make-fire"))
        state.emit(SimEvent(5, EventKind.GIFT, actor = b, tag = "wheel"))
        state.emit(SimEvent(5, EventKind.FIRST_SIGHT, actor = c, tag = "NATURAL_FIRE"))
        state.emit(SimEvent(5, EventKind.JOURNEY, actor = d))

        fun only(id: Int, kind: EventKind) = state.kept(id, kind).single()
        assertEquals(95f to 70, only(a, EventKind.DISCOVERY).let { it.weight to it.feeling.toInt() })
        assertEquals(90f to 60, only(b, EventKind.GIFT).let { it.weight to it.feeling.toInt() })
        assertEquals(35f to 20, only(c, EventKind.FIRST_SIGHT).let { it.weight to it.feeling.toInt() })
        assertEquals(30f to 10, only(d, EventKind.JOURNEY).let { it.weight to it.feeling.toInt() })
        assertEquals("make-fire", only(a, EventKind.DISCOVERY).tag)
    }

    @Test
    fun `of a gift only the node that was asked for is remembered, but all of them by a Perpetual`() {
        val state = makeState()
        val ordinary = state.person()
        val perpetual = state.person()
        state.humans.soul[state.humans.slotOf(perpetual)] = 900
        for (id in listOf(ordinary, perpetual)) {
            state.emit(SimEvent(5, EventKind.GIFT, actor = id, other = 3, tag = "speech"))
            state.emit(SimEvent(5, EventKind.GIFT, actor = id, tag = "writing"))
        }
        assertEquals(listOf("writing"), state.kept(ordinary, EventKind.GIFT).map { it.tag })
        assertEquals(listOf("speech", "writing"), state.kept(perpetual, EventKind.GIFT).map { it.tag })
    }

    @Test
    fun `nobody remembers calm as a disaster`() {
        val state = makeState()
        val near = state.person()
        state.emit(SimEvent(5, EventKind.DISASTER, actor = -1, other = 20, tile = state.humans.tile[0], tag = "CALM"))
        assertTrue(state.kept(near, EventKind.DISASTER).isEmpty())
    }

    @Test
    fun `a lesson gives weight 25 and +10 to the learner and the teacher`() {
        val state = makeState()
        val teacher = state.person()
        val learner = state.person()
        state.emit(SimEvent(5, EventKind.LESSON, actor = learner, other = teacher, tag = "3", actorName = "L", otherName = "T"))

        for ((id, other) in listOf(learner to teacher, teacher to learner)) {
            val m = state.kept(id, EventKind.LESSON).single()
            assertEquals(25f, m.weight)
            assertEquals(10.toByte(), m.feeling)
            assertEquals(other, m.other)
        }
    }

    @Test
    fun `a lesson from a record or by watching gives only the learner a memory`() {
        val state = makeState()
        val learner = state.person()
        state.emit(SimEvent(5, EventKind.LESSON, actor = learner, other = -1, tag = "3"))

        assertEquals(1, state.kept(learner, EventKind.LESSON).size)
    }

    @Test
    fun `a disaster reaches people within its radius only`() {
        val state = makeState(side = 16)
        val centre = 8 * 16 + 8
        val near = state.person(tile = centre + 2)
        val far = state.person(tile = centre + 3 * 16)
        state.emit(SimEvent(5, EventKind.DISASTER, actor = -1, other = 2, tile = centre, tag = "FLOOD"))

        val m = state.kept(near, EventKind.DISASTER).single()
        assertEquals(70f, m.weight)
        assertEquals((-60).toByte(), m.feeling)
        assertEquals("FLOOD", m.tag)
        assertEquals(centre, m.tile)
        assertTrue(state.kept(far, EventKind.DISASTER).isEmpty())
    }

    @Test
    fun `a whole-world disaster, radius -1, reaches everyone`() {
        val state = makeState(side = 16)
        val a = state.person(tile = 0)
        val b = state.person(tile = 255)
        state.emit(SimEvent(5, EventKind.DISASTER, actor = -1, other = -1, tile = 0, tag = "DROUGHT"))

        assertEquals(1, state.kept(a, EventKind.DISASTER).size)
        assertEquals(1, state.kept(b, EventKind.DISASTER).size)
    }

    @Test
    fun `a death gives people in the same block weight 30 and feeling -20, and others nothing`() {
        val state = makeState(side = 16)
        val dead = 500
        val witness = state.person(tile = 1) // block (0, 0)
        val outside = state.person(tile = 15) // block (1, 0)
        state.emit(SimEvent(5, EventKind.DEATH, actor = dead, other = -1, tile = 2, tag = "HUNGER", actorName = "Tamu"))

        val m = state.kept(witness, EventKind.DEATH).single()
        assertEquals(30f, m.weight)
        assertEquals((-20).toByte(), m.feeling)
        assertEquals(dead, m.other)
        assertEquals("Tamu", m.otherName)
        assertTrue(state.kept(outside, EventKind.DEATH).isEmpty())
    }

    @Test
    fun `a bonded person gets weight 50 plus half the bond and feeling minus the bond, and the bond ends`() {
        val state = makeState(side = 16)
        val dead = 500
        val child = state.person(tile = 200) // far away, bonded
        val rival = state.person(tile = 1) // in the block, bonded to a rival
        val friend = state.person(tile = 3) // in the block, bonded, and a witness
        state.bond(child, dead, BondKind.PARENT, 60f)
        state.bond(rival, dead, BondKind.RIVAL, -20f)
        state.bond(friend, dead, BondKind.FRIEND, 40f)
        state.emit(SimEvent(5, EventKind.DEATH, actor = dead, tile = 2, tag = "ACCIDENT"))

        val c = state.kept(child, EventKind.DEATH).single()
        assertEquals(80f, c.weight)
        assertEquals((-60).toByte(), c.feeling)
        assertEquals("PARENT:ACCIDENT", c.tag)

        val r = state.kept(rival, EventKind.DEATH).single()
        assertEquals(40f, r.weight)
        assertEquals(20.toByte(), r.feeling)
        assertEquals("RIVAL:ACCIDENT", r.tag)

        // A bonded person who is also in the block gets the bonded memory only
        val f = state.kept(friend, EventKind.DEATH)
        assertEquals(1, f.size)
        assertEquals(70f, f.single().weight)

        for (id in listOf(child, rival, friend)) assertEquals(0f, bondBetween(state, id, dead))
    }

    @Test
    fun `a death's memory keeps the cause tag and the tile of the death`() {
        val state = makeState(side = 16)
        val dead = 500
        val child = state.person(tile = 200)
        state.bond(child, dead, BondKind.PARENT, 60f)
        state.emit(SimEvent(5, EventKind.DEATH, actor = dead, tile = 77, tag = "AGE"))

        val m = state.kept(child, EventKind.DEATH).single()
        assertEquals("PARENT:AGE", m.tag)
        assertEquals(77, m.tile)
    }

    @Test
    fun `a witnessed death has the plain cause as tag`() {
        val state = makeState(side = 16)
        val witness = state.person(tile = 1)
        state.emit(SimEvent(5, EventKind.DEATH, actor = 500, tile = 2, tag = "HUNGER"))

        assertEquals("HUNGER", state.kept(witness, EventKind.DEATH).single().tag)
    }

    @Test
    fun `the minds of the dead are removed once their bonds have ended`() {
        val state = makeState(side = 16)
        val dead = state.person(tile = 0)
        val alsoDead = state.person(tile = 0)
        val child = state.person(tile = 200)
        state.bond(child, dead, BondKind.PARENT, 60f)
        state.bond(dead, alsoDead, BondKind.FRIEND, 30f)
        state.humans.remove(state.slot(dead))
        state.humans.remove(state.slot(alsoDead))
        state.events += SimEvent(5, EventKind.DEATH, actor = dead, tile = 0, tag = "AGE")
        state.events += SimEvent(5, EventKind.DEATH, actor = alsoDead, tile = 0, tag = "AGE")
        state.runMemory(5)

        assertEquals(setOf(child), state.minds.keys)
        assertTrue(state.minds.getValue(child).bonds.isEmpty())
        assertEquals(1, state.kept(child, EventKind.DEATH).size)
    }

    @Test
    fun `a newborn who dies on the day of birth is remembered by the mother as her child`() {
        val state = makeState(side = 16)
        val mother = state.person(Sex.F, tile = 0)
        val father = state.person(Sex.M, tile = 200)
        val child = state.person(Sex.F, tile = 0, ageYears = 0)
        state.humans.mother[state.slot(child)] = mother
        state.humans.father[state.slot(child)] = father
        state.mindOf(child)
        state.humans.remove(state.slot(child))
        state.events += SimEvent(5, EventKind.BIRTH, actor = child, other = mother, tile = 0, actorName = "Ireka")
        state.events += SimEvent(5, EventKind.DEATH, actor = child, tile = 0, tag = "CHILDBIRTH", actorName = "Ireka")
        state.runMemory(5)

        assertEquals(1, state.kept(mother, EventKind.BIRTH).size)
        val m = state.kept(mother, EventKind.DEATH).single()
        assertEquals(80f, m.weight)
        assertEquals((-60).toByte(), m.feeling)
        assertEquals("CHILD:CHILDBIRTH", m.tag)
        assertEquals(child, m.other)
        assertEquals("Ireka", m.otherName)
        assertTrue(state.minds.getValue(mother).bonds.isEmpty())
        assertFalse(state.minds.containsKey(child))
        // The father is known only while the child is alive
        assertTrue(state.minds[father]?.memories.isNullOrEmpty())
    }

    @Test
    fun `a child whose mother dies giving birth remembers her as a parent`() {
        val state = makeState(side = 16)
        val mother = state.person(Sex.F, tile = 0)
        val child = state.person(Sex.F, tile = 0, ageYears = 0)
        state.humans.mother[state.slot(child)] = mother
        state.mindOf(mother)
        state.humans.remove(state.slot(mother))
        // The order of the two events does not matter
        state.events += SimEvent(5, EventKind.DEATH, actor = mother, tile = 0, tag = "CHILDBIRTH")
        state.events += SimEvent(5, EventKind.BIRTH, actor = child, other = mother, tile = 0)
        state.runMemory(5)

        val m = state.kept(child, EventKind.DEATH).single()
        assertEquals(80f, m.weight)
        assertEquals("PARENT:CHILDBIRTH", m.tag)
        assertTrue(state.minds.getValue(child).bonds.isEmpty())
        assertFalse(state.minds.containsKey(mother))
    }

    @Test
    fun `a lost record and lost knowledge are remembered by the people in the same block`() {
        for (kind in listOf(EventKind.RECORD_LOST, EventKind.KNOWLEDGE_LOST)) {
            val state = makeState(side = 16)
            val near = state.person(tile = 1) // block (0, 0)
            val far = state.person(tile = 15) // block (1, 0)
            state.emit(SimEvent(5, kind, other = 42, tile = 2, tag = "make-fire"))

            val m = state.kept(near, kind).single()
            assertEquals(40f, m.weight)
            assertEquals((-30).toByte(), m.feeling)
            assertEquals("make-fire", m.tag)
            assertEquals(2, m.tile)
            assertEquals(-1, m.other)
            assertTrue(state.minds[far]?.memories.isNullOrEmpty(), "$kind")
        }
    }

    @Test
    fun `lost knowledge with no tile is remembered by nobody`() {
        val state = makeState(side = 16)
        val person = state.person(tile = 0)
        state.emit(SimEvent(5, EventKind.KNOWLEDGE_LOST, tile = -1, tag = "make-fire"))

        assertTrue(state.minds[person]?.memories.isNullOrEmpty())
    }
}
