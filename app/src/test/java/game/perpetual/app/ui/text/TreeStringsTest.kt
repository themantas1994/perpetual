package game.perpetual.app.ui.text

import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/** `tree.xml` matches the data file; run scripts/make-tree-strings.py if not. */
class TreeStringsTest {
    private val tree = TreeLoader.load(javaClass.getResourceAsStream("/tech-tree.json")!!.use { it.readBytes().decodeToString() })
    private val res = TestResources()
    private val pkg = "game.perpetual.app"

    private fun has(name: String) = assertNotEquals(0, res.getIdentifier(name, "string", pkg), name)

    @Test
    fun `every node has its name`() {
        for (node in tree.nodes) {
            has("node_" + node.id.replace('-', '_'))
            assertEquals(node.name, nodeName(res, node.id))
        }
    }

    @Test
    fun `every action and phenomenon has a string`() {
        for (action in tree.actions) has("action_" + action.id)
        assertEquals(Phenomenon.entries.size, tree.phenomena.size)
        for (id in tree.phenomena) has("phenomenon_$id")
    }
}
