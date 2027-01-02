package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** `grant` and `forget` (spec 5.9, 8.1). */
class GiftTest {
    private fun SimState.ids(vararg nodes: String) = nodes.map { node(it) }.toIntArray()

    private fun SimState.give(slot: Int, node: String, ctx: FakeContext = makeContext(1, this)) =
        grant(this, humans.id[slot], node(node), ctx)

    @Test
    fun `a gift brings the missing earlier nodes with it, with no regard to age or resources`() {
        val s = transferState()
        s.tick = 40
        val child = s.soulless(years = 3, knows = arrayOf("gestures"))
        val given = s.give(child, "writing")
        assertArrayEquals(s.ids("speech", "counting", "writing"), given)
        for (id in listOf("speech", "counting", "writing")) {
            assertTrue(s.knows(child, id), id)
            assertEquals(5, s.skill(child, id), id)
            assertEquals(1.toShort(), s.humans.lastUsed[child * s.tree.nodes.size + s.node(id)], id)
            assertEquals(40, s.firstKnown[s.node(id)], id)
            assertEquals(1, s.nodeState[s.node(id)].toInt(), id)
        }
        val events = s.events.of(EventKind.GIFT)
        assertEquals(listOf("speech", "counting", "writing"), events.map { it.tag })
        for (event in events) {
            assertEquals(s.humans.id[child], event.actor)
            assertEquals(s.humans.tile[child], event.tile)
            assertEquals(s.humans.name[child], event.actorName)
            assertTrue(event.keep, "the first ever to know it")
        }
    }

    @Test
    fun `a node that someone has known before goes to no chronicle`() {
        val s = transferState()
        val one = s.soulless()
        val other = s.soulless(17, 16)
        s.give(one, "gestures")
        s.events.clear()
        s.give(other, "gestures")
        assertFalse(s.events.single().keep)
    }

    @Test
    fun `from a choice with none known, the first listed is given`() {
        val s = transferState()
        val slot = s.soulless()
        s.give(slot, "saw")
        assertTrue(s.knows(slot, "metal-tools"))
        assertFalse(s.knows(slot, "iron-tools"))
        assertTrue(s.knows(slot, "saw"))
        val saw = s.tree.node("saw")
        for (node in s.tree.nodes) {
            if (knowsNode(s.humans, slot, node.index)) {
                assertTrue(node.knowledge.all { knowsNode(s.humans, slot, it) }, node.id)
                assertTrue(node.knowledgeAny.all { group -> group.any { knowsNode(s.humans, slot, it) } }, node.id)
            }
        }
        assertEquals(s.node("saw"), saw.index)
    }

    @Test
    fun `a choice that is known already is enough`() {
        val s = transferState()
        val slot = s.soulless()
        s.give(slot, "iron-tools")
        s.events.clear()
        val given = s.give(slot, "saw")
        assertFalse(s.knows(slot, "metal-tools"))
        assertEquals(s.node("saw"), given.last())
    }

    @Test
    fun `a gift of what they know, to nobody, or of nothing, gives nothing`() {
        val s = transferState()
        val ctx = makeContext(1, s)
        val slot = s.soulless(knows = arrayOf("gestures"))
        val id = s.humans.id[slot]
        assertEquals(0, grant(s, id, s.node("gestures"), ctx).size)
        assertEquals(0, grant(s, 999_999, s.node("speech"), ctx).size)
        assertEquals(0, grant(s, id, -1, ctx).size)
        assertEquals(0, grant(s, id, s.tree.nodes.size, ctx).size)
        assertTrue(s.events.isEmpty())
    }

    @Test
    fun `forgetting takes the skill and the known nodes that need it`() {
        val s = transferState()
        val slot = s.soulless()
        s.give(slot, "writing")
        s.setSkill(slot, "counting", 60)
        val removed = forget(s, s.humans.id[slot], s.node("speech"))
        assertArrayEquals(s.ids("speech", "counting", "writing").sortedArray(), removed.sortedArray())
        assertEquals(s.node("speech"), removed[0])
        assertTrue(s.knows(slot, "gestures"))
        for (id in listOf("speech", "counting", "writing")) {
            assertFalse(s.knows(slot, id), id)
            assertEquals(0, s.skill(slot, id), id)
        }
    }

    @Test
    fun `a node with a choice stays while one of the choice is known`() {
        val s = transferState()
        val slot = s.soulless()
        s.give(slot, "iron-tools")
        s.give(slot, "saw")
        s.give(slot, "metal-tools")
        val id = s.humans.id[slot]
        assertTrue(s.knows(slot, "saw"))
        forget(s, id, s.node("metal-tools"))
        assertTrue(s.knows(slot, "saw"))
        forget(s, id, s.node("iron-tools"))
        assertFalse(s.knows(slot, "saw"))
    }

    @Test
    fun `forgetting leaves alone what does not need it, and nothing happens to one who does not know it`() {
        val s = transferState()
        // Someone who has a node without its earlier ones keeps it when something else goes
        val slot = s.soulless(knows = arrayOf("make-fire", "gestures"))
        val id = s.humans.id[slot]
        assertArrayEquals(s.ids("gestures"), forget(s, id, s.node("gestures")))
        assertTrue(s.knows(slot, "make-fire"))
        assertEquals(0, forget(s, id, s.node("speech")).size)
        assertEquals(0, forget(s, 999_999, s.node("make-fire")).size)
        assertEquals(0, forget(s, id, -1).size)
        assertEquals(0, forget(s, id, s.tree.nodes.size).size)
    }
}
