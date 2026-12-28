package game.perpetual.core.contracts

import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.makeWorld
import game.perpetual.core.fixtures.phenomenonIds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContractsTest {
    @Test
    fun `the shipped tech tree is packed with core and uses only names that exist`() {
        val file = checkNotNull(SimState::class.java.getResource("/tech-tree.json")).readText()
        val tree = Json.parseToJsonElement(file).jsonObject
        val nodes = tree.getValue("nodes").jsonArray
        val actions = tree.getValue("actions").jsonArray

        assertEquals(323, nodes.size)
        assertEquals(241, actions.size)
        val tags = nodes.flatMap { it.jsonObject.getValue("needs").jsonArray }.flatMap { it.jsonArray }.map { it.jsonPrimitive.content }
        assertEquals(ResourceTag.entries.map { it.key }.toSet(), tags.toSet())
        assertEquals(Mode.entries.map { it.name }.toSet(), actions.map { text(it, "mode") }.toSet())
        assertEquals(Purpose.entries.map { it.name.lowercase() }.toSet(), actions.map { text(it, "serves") }.toSet())
        val phenomena = nodes.flatMap { it.jsonObject.getValue("exposure").jsonArray }
            .filter { text(it, "kind") == "phenomenon" }
            .map { text(it, "id") }
        assertEquals(phenomenonIds.toSet(), phenomena.toSet())
        assertEquals(56, phenomenonIds.size)
        val experiences = nodes.flatMap { it.jsonObject.getValue("exposure").jsonArray }
            .filter { text(it, "kind") == "experience" }
            .map { text(it, "id") }
            .filter { !it.startsWith("did:") }
        assertEquals(Counter.entries.map { it.name.replace("_", "").lowercase() }.toSet(), experiences.map { it.lowercase() }.toSet())
    }

    @Test
    fun `a node is found by its id`() {
        assertEquals("smelting", fixtureTree.node("smelting").id)
        assertEquals(5, fixtureTree.action("smelt").givenBy)
        assertThrows(NoSuchElementException::class.java) { fixtureTree.node("pottery") }
        assertThrows(NoSuchElementException::class.java) { fixtureTree.action("brew") }
    }

    @Test
    fun `a water body is found by its id, not its position`() {
        val world = makeWorld()
        for (id in intArrayOf(1, 3, 2, 200)) world.bodies += WaterBody(id, "Body $id", WaterKind.LAKE, 0f, 0f, 1f, 6f)
        for (id in intArrayOf(1, 2, 3, 200)) assertEquals(id, world.body(id)?.id)
        assertNull(world.body(0))
        assertNull(world.body(4))
    }

    @Test
    fun `makeState is a world of loam with default air and no life`() {
        val s = makeState()

        assertEquals(16, s.world.side)
        assertEquals(Air(7f, 4f, 0f, 6.5f, 5f), s.world.air)
        assertEquals(s.world.air, s.world.airBase)
        assertEquals(listOf("Loam"), s.world.materials.map { it.name })
        assertEquals(7f, s.world.materials[0].fertility)
        assertTrue(s.world.material.all { it.toInt() == 0 })
        assertTrue(s.world.water.all { it.toInt() == 0 })
        assertEquals(0, s.humans.count + s.animals.count + s.plants.sumOf { it.toInt() })
        assertEquals(fixtureTree, s.tree)
    }

    @Test
    fun `the arrays of a state fit the map`() {
        val s = makeState(side = 24)
        assertEquals(24 * 24 * 24, s.plants.size)
        assertEquals(2 * 2 * 24 * 2, s.plantShift.size)
        assertEquals(3 * 3 * 2, s.signs.size)
        assertEquals(24 * 24, s.supply.size)
        assertEquals(List(6) { -1 }, s.firstKnown.toList())
        assertEquals(10_000 * 6, s.humans.skill.size)
        assertEquals(20_000, s.animals.id.size)
    }

    private fun text(element: JsonElement, key: String): String = element.jsonObject.getValue(key).jsonPrimitive.content
}
