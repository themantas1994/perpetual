package game.perpetual.core.knowledge.tree

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.phenomenonIds
import game.perpetual.core.knowledge.TreeError
import game.perpetual.core.knowledge.TreeLoader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-KNO-2: the shipped file is accepted and each fault of spec 5.1 is refused. */
class TreeLoaderTest {
    private val shipped = javaClass.getResource("/tech-tree.json")!!.readText()
    private val tree: TechTree = TreeLoader.load(shipped)
    private val root = Json.parseToJsonElement(shipped).jsonObject

    @Test
    fun `the shipped file has 323 nodes and 241 actions in file order`() {
        assertEquals(323, tree.nodes.size)
        assertEquals(241, tree.actions.size)
        assertEquals(2, tree.version)
        assertEquals(phenomenonIds, tree.phenomena)
        assertEquals(ids("nodes"), tree.nodes.map { it.id })
        assertEquals(ids("actions"), tree.actions.map { it.id })
        assertEquals((0 until 323).toList(), tree.nodes.map { it.index })
        assertEquals((0 until 241).toList(), tree.actions.map { it.index })
    }

    @Test
    fun `every action is given by exactly the node it names`() {
        for (action in tree.actions) {
            assertEquals(listOf(action.givenBy), tree.nodes.filter { action.index in it.gives }.map { it.index }, action.id)
        }
    }

    @Test
    fun `the nodes of the fixture tree have the same values in the shipped tree`() {
        for (expected in fixtureTree.nodes.filter { it.id != "smelting" }) {
            val node = tree.node(expected.id)
            assertEquals(expected.name, node.name)
            assertEquals(expected.era, node.era)
            assertEquals(expected.knowledge.map { fixtureTree.nodes[it].id }, node.knowledge.map { tree.nodes[it].id })
            assertEquals(expected.exposure, node.exposure, expected.id)
            assertArrayEquals(expected.needs, node.needs, expected.id)
            assertEquals(expected.visible, node.visible)
            assertEquals(expected.minAge, node.minAge)
            assertEquals(expected.dailyChance, node.dailyChance)
            assertEquals(fixtureTree.actions[expected.index].id, tree.actions[node.gives.single()].id)
        }
    }

    @Test
    fun `eras, actions, improvements, experiences and alternatives are read`() {
        assertEquals(1, tree.node("farming").era)
        assertEquals(9, tree.nodes.maxOf { it.era })
        val cut = tree.action("cut")
        assertEquals(Purpose.MAKE, cut.serves)
        assertEquals(Mode.CRAFT, cut.mode)
        assertEquals(0, cut.tier)
        val rotation = tree.node("crop-rotation")
        assertEquals(listOf("sowField"), rotation.improves.map { tree.actions[it].id })
        assertEquals(0, rotation.gives.size)
        assertTrue(Exposure.Did(Instinct.EAT.ordinal, 30) in tree.node("pounding").exposure)
        assertTrue(Exposure.Did(11 + cut.index, 30) in tree.node("spear").exposure)
        assertTrue(Exposure.Experience(Counter.BIRTHS_ATTENDED.ordinal, 2) in tree.node("midwifery").exposure)
        assertTrue(tree.nodes.any { it.knowledgeAny.isNotEmpty() })
        val deposits = tree.nodes.flatMap { it.exposure }.filterIsInstance<Exposure.DepositSeen>()
        assertEquals(10, deposits.size)
        assertTrue(Deposit.PRECIOUS_METAL in deposits.flatMap { it.anyOf })
    }

    @Test
    fun `ids that repeat are refused`() {
        refused("gestures", "repeat") { nodes, _ -> nodes.add(nodes[0]) }
        refused("signal", "repeat") { _, actions -> actions.add(actions[0]) }
    }

    @Test
    fun `a missing referenced id is refused`() {
        refused("speech", "no-such") { n, _ -> n.edit("speech", "knowledge", strings("no-such")) }
        refused("speech", "no-such") { n, _ -> n.edit("speech", "knowledgeAny", JsonArray(listOf(strings("no-such")))) }
        refused("speech", "noSuch") { n, _ -> n.edit("speech", "allows", strings("talk", "noSuch")) }
        refused("speech", "noSuch") { n, _ -> n.edit("speech", "allows", strings("talk", "+noSuch")) }
        refused("speech", "noSuch") { n, _ -> n.edit("speech", "exposure", experience("did:noSuch")) }
        refused("speech", "noSuch") { n, _ -> n.edit("speech", "exposure", experience("noSuch")) }
    }

    @Test
    fun `a cycle is refused`() {
        refused("gestures", "cycle") { n, _ -> n.edit("gestures", "knowledge", strings("gestures")) }
        refused(null, "cycle") { n, _ -> n.edit("gestures", "knowledge", strings("speech")) }
        refused(null, "cycle") { n, _ -> n.edit("gestures", "knowledgeAny", JsonArray(listOf(strings("sharp-stone", "speech")))) }
    }

    @Test
    fun `an unknown tag, mode, purpose or phenomenon is refused`() {
        refused("speech", "mithril") { n, _ -> n.edit("speech", "needs", JsonArray(listOf(strings("wood", "mithril")))) }
        refused("talk", "SING") { _, a -> a.edit("talk", "mode", JsonPrimitive("SING")) }
        refused("talk", "fun") { _, a -> a.edit("talk", "serves", JsonPrimitive("fun")) }
        refused("speech", "aurora") { n, _ -> n.edit("speech", "exposure", exposure("kind" to "phenomenon", "id" to "aurora")) }
    }

    @Test
    fun `an unknown era, exposure kind, property or deposit is refused`() {
        refused("speech", "Space") { n, _ -> n.edit("speech", "era", JsonPrimitive("Space")) }
        refused("speech", "dream") { n, _ -> n.edit("speech", "exposure", exposure("kind" to "dream")) }
        refused("sharp-stone", "shine") { n, _ -> n.editExposure("sharp-stone", "min", JsonObject(mapOf("shine" to JsonPrimitive(1)))) }
        refused("sharp-stone", "smelt") { n, _ -> n.editExposure("sharp-stone", "how", JsonPrimitive("smelt")) }
        refused("speech", "mithril") { n, _ ->
            val deposit = mapOf("kind" to JsonPrimitive("deposit"), "how" to JsonPrimitive("seen"), "min" to JsonPrimitive(3))
            n.edit("speech", "exposure", JsonArray(listOf(JsonObject(deposit + ("anyOf" to strings("mithril"))))))
        }
    }

    @Test
    fun `fewer than 300 nodes are refused`() {
        refused("tech-tree", "300") { n, _ -> while (n.size > 299) n.removeAt(n.lastIndex) }
    }

    @Test
    fun `a node without an exposure or that allows nothing is refused`() {
        refused("speech", "exposure") { n, _ -> n.edit("speech", "exposure", JsonArray(emptyList())) }
        refused("speech", "allows nothing") { n, _ -> n.edit("speech", "allows", JsonArray(emptyList())) }
    }

    @Test
    fun `an action given by no node or by two is refused`() {
        refused("idle", "no node") { _, a -> a.add(JsonObject(a[0] + ("id" to JsonPrimitive("idle")))) }
        refused("speech", "two nodes") { n, _ -> n.edit("speech", "allows", strings("talk", "signal")) }
    }

    @Test
    fun `a did exposure needs an action that a certain earlier node gives`() {
        // Not earlier at all, then the node's own action
        refused("gestures", "cut") { n, _ -> n.edit("gestures", "exposure", experience("did:cut")) }
        refused("speech", "talk") { n, _ -> n.edit("speech", "exposure", experience("did:talk")) }
        // Only one of the two choices leads to `cut`
        refused("cave-art", "cut") { n, _ -> n.caveArtAfter("scavenging", "gestures") }
    }

    @Test
    fun `a did exposure is certain through every choice of an alternative, and instincts need no node`() {
        assertDoesNotThrow { TreeLoader.load(changed { n, _ -> n.caveArtAfter("scavenging", "spear") }) }
        assertDoesNotThrow { TreeLoader.load(changed { n, _ -> n.edit("gestures", "exposure", experience("did:flee")) }) }
    }

    @Test
    fun `text that is not a tree is refused`() {
        for (text in listOf("", "{", "[]", "{}", """{"version": 2, "nodes": 1, "actions": []}""")) {
            assertThrows(TreeError::class.java, { TreeLoader.load(text) }, text)
        }
        refused("speech", "minAge") { n, _ -> n.edit("speech", "minAge", JsonPrimitive("six")) }
        refused("speech", "visible") { n, _ -> n[1] = JsonObject(n[1] - "visible") }
        refused("speech", "needs") { n, _ -> n.edit("speech", "needs", JsonArray(listOf(JsonArray(emptyList())))) }
        refused("speech", "knowledgeAny") { n, _ -> n.edit("speech", "knowledgeAny", JsonArray(listOf(JsonArray(emptyList())))) }
    }

    private fun ids(list: String) = root.getValue(list).jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }

    private fun changed(change: (MutableList<JsonObject>, MutableList<JsonObject>) -> Unit): String {
        val nodes = root.getValue("nodes").jsonArray.map { it.jsonObject }.toMutableList()
        val actions = root.getValue("actions").jsonArray.map { it.jsonObject }.toMutableList()
        change(nodes, actions)
        return JsonObject(root + ("nodes" to JsonArray(nodes)) + ("actions" to JsonArray(actions))).toString()
    }

    /** [id] null: any node will do, as for a cycle. */
    private fun refused(id: String?, reason: String, change: (MutableList<JsonObject>, MutableList<JsonObject>) -> Unit) {
        val text = changed(change)
        val error = assertThrows(TreeError::class.java) { TreeLoader.load(text) }
        if (id != null) assertEquals(id, error.nodeId, error.message)
        assertTrue(reason in error.reason, error.message)
    }

    private fun MutableList<JsonObject>.edit(id: String, key: String, value: JsonElement) {
        val at = indexOfFirst { it.getValue("id").jsonPrimitive.content == id }
        set(at, JsonObject(get(at) + (key to value)))
    }

    /** Changes [key] of the first exposure of node [id]. */
    private fun MutableList<JsonObject>.editExposure(id: String, key: String, value: JsonElement) {
        val node = first { it.getValue("id").jsonPrimitive.content == id }
        val exposure = node.getValue("exposure").jsonArray
        edit(id, "exposure", JsonArray(listOf(JsonObject(exposure[0].jsonObject + (key to value))) + exposure.drop(1)))
    }

    private fun MutableList<JsonObject>.caveArtAfter(vararg choices: String) {
        edit("cave-art", "knowledge", JsonArray(emptyList()))
        edit("cave-art", "knowledgeAny", JsonArray(listOf(strings(*choices))))
        edit("cave-art", "exposure", experience("did:cut"))
    }

    private fun strings(vararg values: String) = JsonArray(values.map { JsonPrimitive(it) })

    private fun exposure(vararg fields: Pair<String, String>) =
        JsonArray(listOf(JsonObject(fields.associate { it.first to JsonPrimitive(it.second) })))

    private fun experience(id: String) = JsonArray(
        listOf(JsonObject(mapOf("kind" to JsonPrimitive("experience"), "id" to JsonPrimitive(id), "atLeast" to JsonPrimitive(1)))),
    )
}
