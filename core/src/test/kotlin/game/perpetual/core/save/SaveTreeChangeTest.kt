package game.perpetual.core.save

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.makeFullState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 9.7: after the tree has changed, nodes and actions are matched by id, and unknown ones are dropped and listed. */
class SaveTreeChangeTest {
    private val old: SimState = makeFullState()

    /** The old tree without `speech` and `talk`, in the opposite order, and with a new node and action at the start. */
    private val new: TechTree = run {
        val nodeIds = listOf("new-node") + old.tree.nodes.map { it.id }.filter { it != "speech" }.reversed()
        val actionIds = listOf("newAction") + old.tree.actions.map { it.id }.filter { it != "talk" }.reversed()
        TechTree(nodeIds.mapIndexed(::node), actionIds.mapIndexed(::action), old.tree.phenomena, version = 3)
    }
    private val nodes = old.tree.nodes.size
    private val actions = old.tree.actions.size
    private val instincts = Instinct.entries.size

    /** The old index of the node at [index] of the new tree, or null if it is new. */
    private fun oldNode(index: Int): Int? = old.tree.nodes.firstOrNull { it.id == new.nodes[index].id }?.index

    private fun oldAction(index: Int): Int? = old.tree.actions.firstOrNull { it.id == new.actions[index].id }?.index

    private fun knows(bits: LongArray, start: Int, node: Int) = bits[start + node / 64] and (1L shl (node % 64)) != 0L

    private fun prepare() = with(old) {
        with(humans) {
            // Slot 0 works at the action that goes, slot 1 at one that stays, slot 2 at an instinct
            action[0] = 1
            doing[0] = (instincts + 1).toShort()
            purpose[0] = 3
            action[1] = 5
            doing[1] = (instincts + 5).toShort()
            purpose[1] = 4
            action[2] = -1
            doing[2] = 3
            known[0] = known[0] or 0b10L
        }
        jobs.clear()
        jobs += Job(tile = 9, action = 5, settlement = 301, workLeft = 1f)
        jobs += Job(tile = 10, action = 1, settlement = 301, workLeft = 2f)
        nodeState[1] = 1
        nodeState[4] = 2
    }

    @Test
    fun `everything that goes by node or action follows the id`() {
        prepare()

        val result = loaded(save(old), new)
        val s = result.state
        val h: Humans = s.humans

        assertEquals(listOf("node:speech", "action:talk"), result.report)
        for (slot in 0 until h.count) {
            for (n in new.nodes.indices) {
                val was = oldNode(n)
                val expectKnown = was != null && knows(old.humans.known, slot * 6, was)
                assertEquals(expectKnown, knows(h.known, slot * 6, n), "known ${new.nodes[n].id} of $slot")
                val skill = was?.let { old.humans.skill[slot * nodes + it] } ?: 0
                assertEquals(skill, h.skill[slot * new.nodes.size + n], "skill ${new.nodes[n].id} of $slot")
                val used = was?.let { old.humans.lastUsed[slot * nodes + it] } ?: 0
                assertEquals(used, h.lastUsed[slot * new.nodes.size + n], "lastUsed ${new.nodes[n].id} of $slot")
            }
            for (i in 0 until instincts) {
                assertEquals(old.humans.did[slot * (instincts + actions) + i], h.did[slot * (instincts + new.actions.size) + i])
            }
            for (a in new.actions.indices) {
                val did = oldAction(a)?.let { old.humans.did[slot * (instincts + actions) + instincts + it] } ?: 0
                assertEquals(did, h.did[slot * (instincts + new.actions.size) + instincts + a], "did ${new.actions[a].id} of $slot")
            }
        }
        // The action that went: no plan any more
        assertEquals(-1, h.action[0].toInt())
        assertEquals(-1, h.doing[0].toInt())
        assertEquals(-1, h.purpose[0].toInt())
        // The one that stayed has its new index
        assertEquals("smelt", new.actions[h.action[1].toInt()].id)
        assertEquals("smelt", new.actions[h.doing[1] - instincts].id)
        assertEquals(4, h.purpose[1].toInt())
        assertEquals(-1, h.action[2].toInt())
        assertEquals(3, h.doing[2].toInt())

        assertEquals(listOf("smelt"), s.jobs.map { new.actions[it.action].id })
        for (n in new.nodes.indices) {
            val was = oldNode(n)
            assertEquals(was?.let { old.firstKnown[it] } ?: -1, s.firstKnown[n], "firstKnown ${new.nodes[n].id}")
            assertEquals(was?.let { old.nodeState[it] } ?: 0, s.nodeState[n], "nodeState ${new.nodes[n].id}")
        }
        assertEquals(old.souls.size, s.souls.size)
        for ((soul, before) in s.souls.zip(old.souls)) {
            for (n in new.nodes.indices) {
                val was = oldNode(n)
                assertEquals(was != null && knows(before.known, 0, was), knows(soul.known, 0, n), "${soul.firstName} ${new.nodes[n].id}")
                assertEquals(was?.let { before.skill[it] } ?: 0, soul.skill[n])
            }
            assertEquals(instincts + new.actions.size, soul.did.size)
            for (a in new.actions.indices) {
                assertEquals(oldAction(a)?.let { before.did[instincts + it] } ?: 0, soul.did[instincts + a])
            }
        }
        assertEquals(listOf("keep-fire"), s.records.map { new.nodes[it.node].id })
    }

    @Test
    fun `a record of a node that is gone is dropped`() {
        val without = TechTree(
            old.tree.nodes.filter { it.id != "keep-fire" }.map { it.id }.mapIndexed(::node),
            new.actions,
            old.tree.phenomena,
            version = 3,
        )
        val result = loaded(save(old), without)
        assertEquals(emptyList<Int>(), result.state.records.map { it.id })
        assertTrue("node:keep-fire" in result.report, "${result.report}")
    }

    private fun node(index: Int, id: String) = TechNode(
        index, id, id, 0, IntArray(0), emptyList(), emptyList(), IntArray(0), IntArray(0), IntArray(0), false, 6, 0.001f,
    )

    private fun action(index: Int, id: String): ActionDef {
        val like = old.tree.actions.first()
        return ActionDef(index, id, like.serves, like.mode, like.tier, givenBy = 0)
    }
}
