package game.perpetual.app.screens.chronicle

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.YearCount
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChronicleDataTest {
    private fun world(): SimState = makeState().apply {
        fun add(tick: Int, kind: EventKind, actor: Int = -1, other: Int = -1) {
            chronicle += SimEvent(tick, kind, actor, other, keep = true)
        }
        add(1, EventKind.DISCOVERY, actor = 1)
        add(2, EventKind.DEATH, actor = 2)
        add(400, EventKind.DEATH, actor = 3, other = 9)
        add(401, EventKind.DISASTER)
        add(402, EventKind.KNOWLEDGE_LOST)
        add(403, EventKind.REBIRTH, actor = 4, other = 9)
        pins += 2
        years += YearCount(births = 2)
        years += YearCount()
        years += YearCount(births = 1)
    }

    private fun ticks(filter: ChronicleFilter) = chronicleYears(readChronicle(world()), filter).flatMap { it.entries }.map { it.tick }

    @Test
    fun `entries are by year, newest first, with the year's totals`() {
        val years = chronicleYears(readChronicle(world()), ChronicleFilter.ALL)
        // Year 3 has only a birth, which is counted and not listed
        assertEquals(listOf(3, 2, 1), years.map { it.year })
        assertEquals(listOf(403, 402, 401, 400, 2, 1), years.flatMap { it.entries }.map { it.tick })
        assertEquals(1, years[0].totals?.births)
        assertEquals(emptyList<SimEvent>(), years[0].entries)
    }

    @Test
    fun `each filter of spec 10_8`() {
        assertEquals(listOf(1), ticks(ChronicleFilter.FIRSTS))
        assertEquals(listOf(2), ticks(ChronicleFilter.PINNED_DEATHS))
        assertEquals(listOf(401), ticks(ChronicleFilter.DISASTERS))
        assertEquals(listOf(402), ticks(ChronicleFilter.LOSSES))
        assertEquals(listOf(403, 400), ticks(ChronicleFilter.PERPETUALS))
    }

    @Test
    fun `firsts leave out foundings and later flights`() {
        val s = makeState()
        s.chronicle += SimEvent(1, EventKind.SETTLEMENT_FOUNDED, keep = true)
        s.chronicle += SimEvent(2, EventKind.JOURNEY, tag = "crewOrbit", keep = true)
        s.chronicle += SimEvent(3, EventKind.JOURNEY, tag = "mineSpace", keep = true)
        s.chronicle += SimEvent(4, EventKind.JOURNEY, tag = "crewOrbit", keep = true)
        val years = chronicleYears(readChronicle(s), ChronicleFilter.FIRSTS)
        assertEquals(listOf(3, 2), years.flatMap { it.entries }.map { it.tick })
    }

    @Test
    fun `an entry keeps its key when newer ones are added`() {
        val s = world()
        val before = readChronicle(s)
        val old = before.entries.associateWith { before.keyOf(it) }
        s.chronicle += SimEvent(500, EventKind.DISASTER, keep = true)
        val after = readChronicle(s)
        assertEquals(old.values.toList(), old.keys.map { after.keyOf(it) })
        assertEquals(after.entries.size, after.entries.map { after.keyOf(it) }.toSet().size)
    }

    @Test
    fun `the entry about something that is gone`() {
        val entries = readChronicle(world()).entries
        assertEquals(400, entries.first { isAbout(it, Ref.Human(3)) }.tick)
        assertEquals(403, entries.first { isAbout(it, Ref.Soul(9)) }.tick)
        assertEquals(null, entries.firstOrNull { isAbout(it, Ref.Tile(0)) })
    }
}
