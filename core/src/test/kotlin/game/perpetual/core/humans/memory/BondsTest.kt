package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.humans.bondBetween
import game.perpetual.core.humans.changeBond
import game.perpetual.core.humans.feelingAt
import game.perpetual.core.humans.remember
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Bonds between people: changes, the limit of 16, partners, quarrels, drift and encounters (4.10, 4.17). */
class BondsTest {
    private fun SimState.kindOf(a: Int, b: Int): BondKind? = mindOf(a).bonds.firstOrNull { it.other == b }?.kind

    private fun SimState.partnered(a: Int): Boolean = mindOf(a).bonds.any { it.kind == BondKind.PARTNER }

    /** Runs the memory system for [days] ticks, starting after the current tick. */
    private fun SimState.days(days: Int) {
        val start = tick
        for (t in 1..days) runMemory(start + t)
    }

    @Test
    fun `changeBond moves the bond both ways and makes a friend bond when there is none`() {
        val state = makeState()
        val a = state.person()
        val b = state.person()
        changeBond(state, a, b, 12f)

        assertEquals(12f, bondBetween(state, a, b))
        assertEquals(12f, bondBetween(state, b, a))
        assertEquals(BondKind.FRIEND, state.kindOf(a, b))
        assertEquals(BondKind.FRIEND, state.kindOf(b, a))

        changeBond(state, a, b, -5f)
        assertEquals(7f, bondBetween(state, a, b))
        assertEquals(7f, bondBetween(state, b, a))
    }

    @Test
    fun `bondBetween is 0 with no bond, and changeBond does nothing for the dead`() {
        val state = makeState()
        val a = state.person()
        assertEquals(0f, bondBetween(state, a, 9999))
        changeBond(state, a, 9999, 10f)
        assertEquals(0f, bondBetween(state, a, 9999))
        assertFalse(state.minds.containsKey(9999))
    }

    @Test
    fun `a bond stays between -100 and 100`() {
        val state = makeState()
        val a = state.person()
        val b = state.person()
        changeBond(state, a, b, 150f)
        assertEquals(100f, bondBetween(state, a, b))
        changeBond(state, a, b, -250f)
        assertEquals(-100f, bondBetween(state, a, b))
    }

    @Test
    fun `a person keeps at most 16 bonds, and a weaker newcomer is refused`() {
        val state = makeState()
        val a = state.person()
        val others = List(16) { state.person() }
        for (o in others) changeBond(state, a, o, 10f)
        val newcomer = state.person()
        changeBond(state, a, newcomer, 5f)

        assertEquals(16, state.mindOf(a).bonds.size)
        assertEquals(0f, bondBetween(state, a, newcomer))
    }

    @Test
    fun `a stronger newcomer takes the place of the weakest friend`() {
        val state = makeState()
        val a = state.person()
        val others = List(16) { state.person() }
        for ((i, o) in others.withIndex()) changeBond(state, a, o, 10f + i)
        val newcomer = state.person()
        changeBond(state, a, newcomer, 50f)

        assertEquals(16, state.mindOf(a).bonds.size)
        assertEquals(50f, bondBetween(state, a, newcomer))
        assertEquals(0f, bondBetween(state, a, others[0]))
        assertEquals(11f, bondBetween(state, a, others[1]))
    }

    @Test
    fun `a family bond from a birth is always added, and drops the weakest friend`() {
        val state = makeState()
        val a = state.person()
        val friends = List(16) { state.person() }
        for (o in friends) changeBond(state, a, o, 10f)
        val child = state.person(ageYears = 0)
        state.humans.mother[state.slot(child)] = a
        state.events += SimEvent(1, EventKind.BIRTH, actor = child, other = a)
        state.runMemory(1)

        assertEquals(60f, bondBetween(state, a, child))
        assertEquals(16, state.mindOf(a).bonds.size)
        assertEquals(15, state.mindOf(a).bonds.count { it.kind == BondKind.FRIEND })
    }

    @Test
    fun `a full set of family and partner bonds refuses a friend`() {
        val state = makeState()
        val a = state.person()
        val family = List(16) { state.person() }
        for (o in family) state.bond(a, o, BondKind.CHILD, 60f)
        val stranger = state.person()
        changeBond(state, a, stranger, 90f)

        assertEquals(0f, bondBetween(state, a, stranger))
        assertEquals(16, state.mindOf(a).bonds.size)
    }

    @Test
    fun `two adults of opposite sex with a bond above 40 become partners in time`() {
        val state = makeState()
        val a = state.person(Sex.F, settlement = 1)
        val b = state.person(Sex.M, settlement = 1)
        state.addSettlement(1)
        state.bond(a, b, BondKind.FRIEND, 50f)

        var day = 0
        while (!state.partnered(a) && day < 3000) {
            day++
            state.runMemory(day)
        }

        assertTrue(state.partnered(a), "no partnership in 3000 days")
        assertEquals(BondKind.PARTNER, state.kindOf(a, b))
        assertEquals(BondKind.PARTNER, state.kindOf(b, a))
        assertEquals(1, state.minds.getValue(a).memories.count { it.kind == EventKind.PARTNERED })
        assertEquals(1, state.minds.getValue(b).memories.count { it.kind == EventKind.PARTNERED })
    }

    @Test
    fun `partners are never made from same-sex, child, sibling, under-18, unbonded or bond-of-40 pairs`() {
        for (seed in 1L..20L) {
            val state = makeState()
            val women = state.person(Sex.F)
            val woman = state.person(Sex.F)
            state.bond(women, woman, BondKind.FRIEND, 90f)

            // 5 years old, so still under 18 at the end of the 3,000 days
            val child = state.person(Sex.M, ageYears = 5)
            val adult = state.person(Sex.F)
            state.bond(adult, child, BondKind.FRIEND, 90f)

            val mother = state.person(Sex.F)
            val son = state.person(Sex.M)
            state.humans.mother[state.slot(son)] = mother
            state.bond(mother, son, BondKind.FRIEND, 90f)

            val sibling1 = state.person(Sex.F)
            val sibling2 = state.person(Sex.M)
            state.humans.mother[state.slot(sibling1)] = 7777
            state.humans.mother[state.slot(sibling2)] = 7777
            state.bond(sibling1, sibling2, BondKind.FRIEND, 90f)

            val edge = state.person(Sex.F)
            val other = state.person(Sex.M)
            state.bond(edge, other, BondKind.FRIEND, 40f)

            // A pair that may partner, to show that the run does make partnerships
            val bride = state.person(Sex.F)
            val groom = state.person(Sex.M)
            state.bond(bride, groom, BondKind.FRIEND, 90f)

            for (day in 1..3000) state.runMemory(day, seed)

            assertEquals(BondKind.PARTNER, state.kindOf(bride, groom), "seed $seed")
            for (id in listOf(women, adult, mother, sibling1, edge)) assertFalse(state.partnered(id), "seed $seed, person $id")
        }
    }

    @Test
    fun `only the woman's turn rolls for a partnership`() {
        val state = makeState()
        val woman = state.person(Sex.F)
        val man = state.person(Sex.M)
        state.bond(woman, man, BondKind.FRIEND, 90f)
        assertTrue(woman % 8 != man % 8)

        for (turn in 0 until 400) state.runMemory(8 * turn + man % 8)
        assertFalse(state.partnered(woman), "the man's turn made a partnership")

        for (turn in 400 until 800) state.runMemory(8 * turn + woman % 8)
        assertEquals(BondKind.PARTNER, state.kindOf(woman, man))
        assertEquals(BondKind.PARTNER, state.kindOf(man, woman))
    }

    @Test
    fun `two women with the same turn do not both take one man`() {
        for (seed in 1L..20L) {
            val state = makeState()
            val first = state.person(Sex.F)
            val man = state.person(Sex.M)
            repeat(6) { state.person(Sex.M) }
            val second = state.person(Sex.F)
            assertEquals(first % 8, second % 8)
            state.bond(first, man, BondKind.FRIEND, 90f)
            state.bond(second, man, BondKind.FRIEND, 90f)

            for (day in 1..2000) state.runMemory(day, seed)

            assertEquals(1, state.mindOf(man).bonds.count { it.kind == BondKind.PARTNER }, "seed $seed")
            assertEquals(1, listOf(first, second).count { state.partnered(it) }, "seed $seed")
        }
    }

    @Test
    fun `4,000 pairs over 8 ticks give about 309 partnerships`() {
        val state = makeState(side = 64)
        val women = IntArray(4000)
        for (i in women.indices) {
            women[i] = state.person(Sex.F)
            val man = state.person(Sex.M)
            state.bond(women[i], man, BondKind.FRIEND, 50f)
        }

        for (day in 1..8) state.runMemory(day)

        val partnerships = women.count { state.partnered(it) }
        assertTrue(partnerships in 239..379, "$partnerships partnerships, expected 309 +- 70")
    }

    @Test
    fun `someone already partnered does not take a second partner`() {
        val state = makeState()
        val a = state.person(Sex.F)
        val husband = state.person(Sex.M)
        val lover = state.person(Sex.M)
        state.bond(a, husband, BondKind.PARTNER, 70f)
        state.bond(a, lover, BondKind.FRIEND, 90f)

        state.days(3000)

        assertEquals(BondKind.FRIEND, state.kindOf(a, lover))
        assertEquals(BondKind.PARTNER, state.kindOf(a, husband))
    }

    @Test
    fun `a partner quarrel below -20 ends the partnership at once and keeps the bond as friendship`() {
        val state = makeState()
        val a = state.person(Sex.F)
        val b = state.person(Sex.M)
        state.bond(a, b, BondKind.PARTNER, 0f)
        changeBond(state, a, b, -21f)

        assertEquals(BondKind.FRIEND, state.kindOf(a, b))
        assertEquals(BondKind.FRIEND, state.kindOf(b, a))
        assertEquals(-21f, bondBetween(state, a, b))
        assertEquals(-21f, bondBetween(state, b, a))
    }

    @Test
    fun `a partner at exactly -20 stays a partner`() {
        val state = makeState()
        val a = state.person(Sex.F)
        val b = state.person(Sex.M)
        state.bond(a, b, BondKind.PARTNER, 0f)
        changeBond(state, a, b, -20f)

        assertEquals(BondKind.PARTNER, state.kindOf(a, b))
        assertEquals(BondKind.PARTNER, state.kindOf(b, a))
    }

    @Test
    fun `a settlement's turn moves its bonds by 0 point 8 times the average sociability, the other 7 ticks do not`() {
        val state = makeState()
        val a = state.person(settlement = 1)
        val b = state.person(settlement = 1)
        state.addSettlement(1)
        state.setSociability(a, 0.2f)
        state.setSociability(b, 0.8f)
        state.bond(a, b, BondKind.FRIEND, 10f)

        // Settlement 1 has its turn on the ticks that leave 1 when divided by 8
        for (tick in 2..8) {
            state.runMemory(tick)
            assertEquals(10f, bondBetween(state, a, b), "tick $tick is not its turn")
        }
        state.runMemory(9)

        assertEquals(10.4f, bondBetween(state, a, b), 1e-4f)
        assertEquals(10.4f, bondBetween(state, b, a), 1e-4f)
    }

    @Test
    fun `bonds do not drift between people in different settlements`() {
        val state = makeState()
        val a = state.person(settlement = 1)
        val b = state.person(settlement = 2)
        state.addSettlement(1)
        state.addSettlement(2)
        state.bond(a, b, BondKind.FRIEND, 10f)
        state.days(8)

        assertEquals(10f, bondBetween(state, a, b))
    }

    @Test
    fun `chance encounters in a settlement make a friend bond`() {
        // Ten turns, so that one of 20 seeds fails with a chance of about 2 in a million million
        for (seed in 1L..20L) {
            val state = makeState()
            val a = state.person(settlement = 1)
            val b = state.person(settlement = 1)
            state.addSettlement(1)
            for (day in 1..80) state.runMemory(day, seed)

            assertEquals(BondKind.FRIEND, state.kindOf(a, b), "seed $seed: no encounter in 80 days")
            assertEquals(BondKind.FRIEND, state.kindOf(b, a), "seed $seed")
        }
    }

    @Test
    fun `dropping a bond removes it from both people`() {
        val state = makeState()
        val a = state.person()
        val others = List(16) { state.person() }
        for ((i, o) in others.withIndex()) changeBond(state, a, o, 10f + i)
        val newcomer = state.person()
        changeBond(state, a, newcomer, 50f)

        assertTrue(state.mindOf(others[0]).bonds.none { it.other == a }, "the dropped friend still holds the bond")
        assertEquals(50f, bondBetween(state, newcomer, a))
    }

    @Test
    fun `a bond that one side has no room for changes neither`() {
        val state = makeState()
        val full = state.person()
        val friends = List(16) { state.person() }
        for (o in friends) changeBond(state, full, o, 30f)
        val other = state.person()
        val otherFriends = List(16) { state.person() }
        for (o in otherFriends) changeBond(state, other, o, 5f)

        // `other` would drop a friend for it, `full` would not
        changeBond(state, other, full, 20f)

        assertEquals(0f, bondBetween(state, other, full))
        assertEquals(0f, bondBetween(state, full, other))
        for (o in otherFriends) assertEquals(5f, bondBetween(state, o, other))
        assertEquals(16, state.mindOf(other).bonds.size)
    }

    @Test
    fun `a family bond that a full parent has no room for is on neither side, and the birth is still remembered`() {
        val state = makeState()
        val mother = state.person(Sex.F)
        val family = List(16) { state.person() }
        for (o in family) state.bond(mother, o, BondKind.CHILD, 60f)
        val newborn = state.person(ageYears = 0)
        state.humans.mother[state.slot(newborn)] = mother
        state.events += SimEvent(1, EventKind.BIRTH, actor = newborn, other = mother)
        state.runMemory(1)

        assertEquals(0f, bondBetween(state, mother, newborn))
        assertEquals(0f, bondBetween(state, newborn, mother))
        assertEquals(16, state.mindOf(mother).bonds.size)
        assertEquals(1, state.mindOf(mother).memories.count { it.kind == EventKind.BIRTH })
    }

    @Test
    fun `a family bond that drops a friend removes it from the friend too`() {
        val state = makeState()
        val a = state.person()
        val friends = List(16) { state.person() }
        for ((i, o) in friends.withIndex()) changeBond(state, a, o, 10f + i)
        val child = state.person(ageYears = 0)
        state.humans.mother[state.slot(child)] = a
        state.events += SimEvent(1, EventKind.BIRTH, actor = child, other = a)
        state.runMemory(1)

        assertTrue(state.mindOf(friends[0]).bonds.none { it.other == a })
        assertEquals(60f, bondBetween(state, child, a))
    }

    @Test
    fun `a bond to a family member keeps its kind when it drifts`() {
        val state = makeState()
        val parent = state.person(settlement = 1)
        val child = state.person(settlement = 1, ageYears = 0)
        state.addSettlement(1)
        state.bond(parent, child, BondKind.CHILD, 60f)
        state.runMemory(1)

        assertEquals(BondKind.CHILD, state.kindOf(parent, child))
        assertEquals(BondKind.PARENT, state.kindOf(child, parent))
    }

    @Test
    fun `feelingAt adds the feelings of the memories of one tile`() {
        val state = makeState()
        val id = state.person()
        remember(state, id, memoryOf(0, weight = 50f, feeling = 10, tile = 5))
        remember(state, id, memoryOf(1, weight = 50f, feeling = -30, tile = 5))
        remember(state, id, memoryOf(2, weight = 50f, feeling = 50, tile = 6))

        assertEquals(-20f, feelingAt(state, id, 5))
        assertEquals(50f, feelingAt(state, id, 6))
        assertEquals(0f, feelingAt(state, id, 7))
        assertEquals(0f, feelingAt(state, 9999, 5))
    }
}
