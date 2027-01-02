package game.perpetual.app.screens.tree

import game.perpetual.app.R
import game.perpetual.app.ui.text.TestResources
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The fixture tree: gestures 0, speech 1, sharp stone 2, keep fire 3, make fire 4, smelting 5. */
class TreeDataTest {
    @Test
    fun `each node says who has it`() {
        val s = makeState()
        s.makeHuman { slot -> known[slot * 6] = 0b11 }
        s.makeHuman { slot -> known[slot * 6] = 0b1 }
        s.records += Record(9, 2, 0, 0, RecordMaterial.CLAY, 1, 0, 50f)
        val lines = readTree(s)
        assertEquals(listOf(2, 1, 0, 0, 0, 0), lines.map { it.holders })
        assertEquals(listOf(Held.LIVING, Held.LIVING, Held.REMEMBERED, Held.NOBODY, Held.NOBODY, Held.NOBODY), lines.map { it.held })
    }

    @Test
    fun `a page tells what the person meets and what is near the largest settlement`() {
        val s = makeState()
        s.settlements += Settlement(7, "Ireka", 0, 0, -1, 0, 0, FloatArray(22), false, 0f, 0f)
        val ona = s.makeHuman { slot ->
            settlement[slot] = 7
            name[slot] = "Ona"
            known[slot * 6] = 0b1000
        }
        s.chronicle += SimEvent(400, EventKind.DISCOVERY, actor = ona, tag = "keep-fire", actorName = "Ona", keep = true)
        val ctx = makeContext()
        ctx.resources.distances[ResourceTag.FIRE] = 1

        val page = readNode(s, ctx, 4, ona)!!
        assertEquals(listOf(true), page.earlier.map { it.met })
        // Make fire needs sparks seen, fire, and wood or stone
        assertEquals(listOf(false), page.experiences.map { it.met })
        assertEquals(listOf(true, false), page.needs.map { it.met })
        assertEquals(listOf(true, false), page.needs.map { it.near })
        assertEquals("Ireka", page.settlement)
        assertEquals(listOf("lightFire"), page.gives)
        assertEquals(listOf(false, true), listOf(page.person!!.knows, page.person!!.oldEnough))

        val known = readNode(s, ctx, 3)!!
        assertEquals(listOf(ona), known.holders.map { it.id })
        assertEquals(listOf("Ona", 2), listOf(known.first!!.name, known.first!!.year))
        assertNull(known.person)
        assertEquals(listOf<Boolean?>(null), known.experiences.map { it.met })
        assertNull(readNode(s, ctx, 99))
    }

    @Test
    fun `without a settlement nothing is said to be near it`() {
        val page = readNode(makeState(), makeContext(), 4)!!
        assertEquals(listOf<Boolean?>(null, null), page.needs.map { it.near })
    }

    @Test
    fun `a rough stone is met only when hardness and edge are in one piece`() {
        val s = makeState()
        val id = s.makeHuman { slot ->
            bestHandled[slot * 18] = 60
            bestHandled[slot * 18 + 1] = 60
        }
        assertEquals(listOf(false), readNode(s, makeContext(), 2, id)!!.experiences.map { it.met })
        s.humans.bestHandled[s.humans.slotOf(id) * 18 + 17] = 60
        assertEquals(listOf(true), readNode(s, makeContext(), 2, id)!!.experiences.map { it.met })
    }

    @Test
    fun `what was handled was seen as well`() {
        val tree = TreeLoader.load(javaClass.getResourceAsStream("/tech-tree.json")!!.use { it.readBytes().decodeToString() })
        val node = tree.nodes.first { it.id == "ore-finding" }
        val s = makeState(tree = tree)
        val id = s.makeHuman { slot -> for (at in 5 until 17) bestHandled[slot * 18 + at] = 100 }
        val page = readNode(s, makeContext(), node.index, id)!!
        val deposits = page.experiences.filter { it.exposure is Exposure.DepositSeen }
        assertTrue(deposits.isNotEmpty())
        assertTrue(deposits.all { it.met == true })
    }

    @Test
    fun `parts of a sentence are joined with their spaces`() {
        val res = TestResources()
        val material = Exposure.MaterialSeen(handled = true, min = mapOf("hardness" to 4f, "edge" to 4f))
        assertTrue(" and " in exposureText(res, material, emptyList()))
        val deposits = Exposure.DepositSeen(anyOf = listOf(Deposit.COPPER, Deposit.TIN), handled = false, min = 1f)
        assertTrue(" or " in exposureText(res, deposits, emptyList()))
        assertEquals(" · ", res.getString(R.string.people_separator))
    }

    @Test
    fun `every requirement of the shipped tree has words`() {
        val tree = TreeLoader.load(javaClass.getResourceAsStream("/tech-tree.json")!!.use { it.readBytes().decodeToString() })
        val actions = tree.actions.map { it.id }
        val res = TestResources()
        for (node in tree.nodes) {
            for (exposure in node.exposure) {
                val text = exposureText(res, exposure, actions)
                assertTrue(text.isNotBlank() && "null" !in text && "“”" !in text && "_" !in text, "${node.id}: $text")
            }
        }
    }
}
