package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The formula of spec 4.6. */
class EffectTest {
    private val improvers = shippedTree.nodes.filter { action("cut").index in it.improves.toList() }

    @Test
    fun `tier, skill, better nodes, trait and tools multiply`() {
        val s = peopleState(side = 16)
        val town = s.town(100).also { it.toolLevel = 5f }
        val better = improvers.take(2)
        assertEquals(2, better.size, "cut needs two nodes that improve it")
        val slot = s.person(100, town) {
            learnTo(it, "cut", skill = 40)
            better.forEach { node -> learn(it, node.id) }
            trait(it, Trait.DEXTERITY, 0.8f)
        }
        // Tier 0; dexterity for a craft; no machine
        val expected = 1f * (0.5f + 0.4f) * (1 + 0.25f * 2) * (0.7f + 0.6f * 0.8f) * (1 + 0.1f * 5)
        assertEquals(expected, effect(s, slot, action("cut")), 1e-5f)

        town.aid[Aid.MACHINES.ordinal] = 7f
        assertEquals(expected * (1 + 0.1f * 3), effect(s, slot, action("cut")), 1e-4f, "log2(8) is 3")
    }

    @Test
    fun `eight better nodes are the most that count`() {
        fun effectWith(better: Int): Float {
            val nodes = List(better + 1) { i ->
                val improves = if (i > 0) intArrayOf(0) else IntArray(0)
                TechNode(i, "n$i", "", 0, IntArray(0), emptyList(), emptyList(), IntArray(0), IntArray(0), improves, false, 6, 0f)
            }
            val tree = TechTree(nodes, listOf(ActionDef(0, "count", Purpose.RECORD, Mode.LEDGER, 0, 0)), emptyList(), 2)
            val s = makeState(16, tree)
            val slot = s.person(100) { it -> known[it * 6] = (1L shl nodes.size) - 1 }
            return effect(s, slot, tree.actions[0])
        }
        assertEquals(0.5f * (1 + 0.25f * 7), effectWith(7), 1e-5f)
        assertEquals(0.5f * 3, effectWith(8), 1e-5f)
        assertEquals(0.5f * 3, effectWith(10), 1e-5f)
    }

    @Test
    fun `machines help only farming, crafts, metal, digging, factories and homes`() {
        val s = peopleState(side = 16)
        val town = s.town(100)
        val slot = s.person(100, town)
        val before = shippedTree.actions.associate { it.id to effect(s, slot, it) }
        town.aid[Aid.MACHINES.ordinal] = 1f
        val helped = setOf(Mode.FARM, Mode.CRAFT, Mode.SMELT, Mode.EXTRACT, Mode.FACTORY, Mode.BUILD_HOME)
        for (a in shippedTree.actions) {
            assertEquals(if (a.mode in helped) 1.1f else 1f, effect(s, slot, a) / before.getValue(a.id), 1e-4f, a.id)
        }
    }

    @Test
    fun `strength digs, carries and builds, dexterity crafts, hunts and heals`() {
        fun ratio(id: String, trait: Trait): Float {
            val s = peopleState(side = 16)
            val weak = s.person(100) { trait(it, trait, 0f) }
            val strong = s.person(100) { trait(it, trait, 1f) }
            return effect(s, strong, action(id)) / effect(s, weak, action(id))
        }
        val full = 1.3f / 0.7f
        for (id in listOf("carry", "dig", "mine", "buildHut", "digWell", "buildRoad")) {
            assertEquals(full, ratio(id, Trait.STRENGTH), 1e-4f, id)
            assertEquals(1f, ratio(id, Trait.DEXTERITY), 1e-4f, id)
        }
        for (id in listOf("hunt", "cut", "smelt", "operate", "wearHides")) {
            assertEquals(full, ratio(id, Trait.DEXTERITY), 1e-4f, id)
            assertEquals(1f, ratio(id, Trait.STRENGTH), 1e-4f, id)
        }
        for (id in listOf("write", "talk", "calculate", "keepLaw")) {
            assertEquals(1f, ratio(id, Trait.STRENGTH), 1e-4f, id)
            assertEquals(1f, ratio(id, Trait.DEXTERITY), 1e-4f, id)
        }
    }

    @Test
    fun `age, sickness and tiredness are not in the effect`() {
        val s = peopleState(side = 16)
        val well = s.person(100)
        val ill = s.person(100) {
            infection[it] = 1
            needs[it * 5 + 2] = 100f
            age(it, 7f)
        }
        assertEquals(effect(s, well, action("cut")), effect(s, ill, action("cut")))
        assertTrue(effect(s, well, action("cut")) > 0)
    }
}
