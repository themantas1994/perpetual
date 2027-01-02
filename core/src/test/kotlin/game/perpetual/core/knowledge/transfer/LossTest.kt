package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.god.removeRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-KNO-8: when the last living holder of a node is gone (spec 5.11). */
class LossTest {
    private val system = TransferSystem(Answers())

    private fun SimState.day(ctx: FakeContext = everywhere()) {
        events.clear()
        run(system, ctx, 1)
    }

    private fun SimState.die(slot: Int) = humans.remove(slot)

    private fun SimState.news(): List<SimEvent> =
        events.filter { it.kind == EventKind.KNOWLEDGE_LOST || it.kind == EventKind.KNOWLEDGE_DORMANT }

    private fun SimState.soul(id: Int, waitingSince: Int, vararg nodes: String): Soul {
        val known = LongArray(KNOWN_LONGS)
        for (n in nodes) known[node(n) / 64] = known[node(n) / 64] or (1L shl (node(n) % 64))
        return Soul(
            id, "Ona", waitingSince, ArrayList(), ArrayList(), ArrayList(), IntArray(0), known, ByteArray(tree.nodes.size), 0,
            ByteArray(18), ByteArray(18), ShortArray(10), ShortArray(Instinct.entries.size + tree.actions.size),
        ).also { souls += it }
    }

    @Test
    fun `the last holder dies unrecorded and the knowledge is lost`() {
        val s = transferState()
        val one = s.soulless(knows = arrayOf("keep-fire"))
        s.soulless(17, 16, knows = arrayOf("keep-fire"))
        s.day()
        assertEquals(1, s.nodeState[s.node("keep-fire")].toInt())
        assertTrue(s.news().isEmpty())
        s.die(one)
        s.day()
        assertTrue(s.news().isEmpty(), "one still knows it")
        s.die(0)
        s.day()
        val lost = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_LOST, lost.kind)
        assertEquals("keep-fire", lost.tag)
        assertEquals(-1, lost.tile)
        assertEquals(-1, lost.actor)
        assertEquals(-1, lost.other)
        assertTrue(lost.keep)
        assertEquals(0, s.nodeState[s.node("keep-fire")].toInt())
        s.day()
        assertTrue(s.news().isEmpty(), "told once")
    }

    @Test
    fun `with a record it lies dormant, and a reader regains it`() {
        val s = transferState()
        val tongue = s.language()
        val holder = s.soulless(2, 2, knows = arrayOf("keep-fire"))
        val record = s.record("keep-fire", language = tongue)
        s.day()
        s.die(holder)
        s.day()
        val dormant = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_DORMANT, dormant.kind)
        assertEquals("keep-fire", dormant.tag)
        assertEquals(record.tile, dormant.tile)
        assertTrue(dormant.keep)
        assertEquals(2, s.nodeState[s.node("keep-fire")].toInt())
        s.day()
        assertTrue(s.news().isEmpty())

        val reader = s.soulless(17, 16, knows = arrayOf("gestures", "speech", "counting", "writing"))
        s.humans.doing[reader] = Instinct.EAT.ordinal.toShort()
        s.speaks(reader, tongue)
        s.events.clear()
        s.run(system, s.everywhere(), days = 900)
        assertTrue(s.knows(reader, "keep-fire"))
        assertTrue(s.news().isEmpty(), "nothing to tell when it comes back")
        assertEquals(1, s.nodeState[s.node("keep-fire")].toInt())
    }

    @Test
    fun `a soul between lives keeps it dormant, in the queue or in a womb`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("keep-fire"))
        s.day()
        // The Perpetual dies and the soul waits, or is on its way back: waitingSince is set either way
        val soul = s.soul(5, waitingSince = 0, "keep-fire")
        s.die(holder)
        s.day()
        val dormant = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_DORMANT, dormant.kind)
        assertEquals(-1, dormant.tile)
        // The soul is removed by the player: now it is lost
        s.souls.remove(soul)
        s.day()
        assertEquals(EventKind.KNOWLEDGE_LOST, s.news().single().kind)
    }

    @Test
    fun `the soul of a living Perpetual holds nothing of its own`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("keep-fire"))
        // As B12 leaves it while a body holds the live data: a stale copy counts for nothing
        s.soul(5, waitingSince = -1, "keep-fire")
        s.day()
        s.die(holder)
        s.day()
        assertEquals(EventKind.KNOWLEDGE_LOST, s.news().single().kind)
    }

    @Test
    fun `losing the last record of a dormant node loses it where the record was`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("keep-fire"))
        val record = s.record("keep-fire", x = 9, y = 9, material = RecordMaterial.PAPER)
        s.day()
        s.die(holder)
        s.day()
        record.condition = 10f
        s.world.fireDays[record.tile] = 2
        s.day()
        assertEquals(listOf(record.id), s.events.of(EventKind.RECORD_LOST).map { it.other })
        val lost = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_LOST, lost.kind)
        assertEquals(record.tile, lost.tile)
    }

    @Test
    fun `a last record that the player destroyed loses it where the record was`() {
        val s = transferState()
        s.record("keep-fire", language = s.language())
        s.day()
        val record = s.records.single()
        val ctx = s.everywhere()
        s.events.clear()
        removeRecord(s, record.id, ctx)
        s.run(system, ctx, 1)
        val lost = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_LOST to record.tile, lost.kind to lost.tile)
    }

    @Test
    fun `a node that only a new record holds was not remembered before, so nothing is told`() {
        val s = transferState()
        s.day()
        s.record("keep-fire", language = s.language())
        s.day()
        assertEquals(2, s.nodeState[s.node("keep-fire")].toInt())
        assertTrue(s.news().isEmpty())
    }

    @Test
    fun `the holder and the record gone on one day lose it where the record was`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("keep-fire"))
        val record = s.record("keep-fire", x = 9, y = 9)
        s.day()
        s.die(holder)
        record.condition = 0f
        s.day()
        val lost = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_LOST, lost.kind)
        assertEquals(record.tile, lost.tile)
    }

    @Test
    fun `a digital record holds a node only with power within reach`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("keep-fire"))
        s.record("keep-fire", material = RecordMaterial.DIGITAL)
        val ctx = s.everywhere()
        ctx.resources.distances.remove(ResourceTag.POWER)
        s.day(ctx)
        s.die(holder)
        s.day(ctx)
        assertEquals(EventKind.KNOWLEDGE_LOST, s.news().single().kind)
    }

    @Test
    fun `forgetting, or a gift taken before the next day, is noticed`() {
        val s = transferState()
        val slot = s.soulless()
        val id = s.humans.id[slot]
        s.day()
        // Both happen while the game is paused, before any tick has seen the node held
        grant(s, id, s.node("gestures"), s.everywhere())
        forget(s, id, s.node("gestures"))
        s.day()
        val lost = s.news().single()
        assertEquals(EventKind.KNOWLEDGE_LOST, lost.kind)
        assertEquals("gestures", lost.tag)
    }

    @Test
    fun `a node that is found out by another system is counted as held`() {
        val s = transferState()
        val slot = s.soulless()
        s.day()
        s.teach(slot, "gestures")
        s.day()
        assertEquals(1, s.nodeState[s.node("gestures")].toInt())
        assertTrue(s.news().isEmpty())
    }
}
