package game.perpetual.tools.treecheck

import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.ResourceTag.BAUXITE
import game.perpetual.core.contracts.ResourceTag.CLAY
import game.perpetual.core.contracts.ResourceTag.COAL
import game.perpetual.core.contracts.ResourceTag.COPPER
import game.perpetual.core.contracts.ResourceTag.IRON
import game.perpetual.core.contracts.ResourceTag.LEAD
import game.perpetual.core.contracts.ResourceTag.LODESTONE
import game.perpetual.core.contracts.ResourceTag.OIL
import game.perpetual.core.contracts.ResourceTag.PRECIOUS_METAL
import game.perpetual.core.contracts.ResourceTag.RIVER
import game.perpetual.core.contracts.ResourceTag.SALTPETRE
import game.perpetual.core.contracts.ResourceTag.SHARP_STONE
import game.perpetual.core.contracts.ResourceTag.SULFUR
import game.perpetual.core.contracts.ResourceTag.TAME_ANIMAL
import game.perpetual.core.contracts.ResourceTag.TIN
import game.perpetual.core.contracts.ResourceTag.URANIUM
import game.perpetual.core.contracts.ResourceTag.WOOD
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TreeCheckTest {
    private val shipped = TreeLoader::class.java.getResource("/tech-tree.json")!!.readText()

    @TempDir
    lateinit var folder: File

    /** The table of spec 6.2: nodes still reachable when one resource is missing from the whole world. */
    @Test
    fun `the reach counts are those of spec 6-2`() {
        val expected = mapOf(
            COPPER to 245, TIN to 322, LEAD to 322, PRECIOUS_METAL to 297, IRON to 216, LODESTONE to 247, SULFUR to 315,
            SALTPETRE to 319, BAUXITE to 310, URANIUM to 314, COAL to 305, OIL to 295, WOOD to 89, SHARP_STONE to 45,
            TAME_ANIMAL to 304, RIVER to 316, CLAY to 142,
        )
        val tree = TreeLoader.load(shipped)
        assertEquals(323, reachable(tree))
        for ((tag, count) in expected) assertEquals(count, reachable(tree, tag), tag.key)
        val deposits = arrayOf(
            COPPER, TIN, LEAD, IRON, PRECIOUS_METAL, LODESTONE, SULFUR, SALTPETRE, COAL, OIL, BAUXITE, URANIUM,
        )
        assertEquals(177, reachable(tree, *deposits))
        assertEquals(expected.size + 1, reachTable.size)
    }

    @Test
    fun `the shipped file passes`() {
        assertEquals(0, treeCheck(emptyList()))
    }

    @Test
    fun `a file that the loader refuses, a changed count and a missing file fail`() {
        assertEquals(1, treeCheck(listOf(file("broken", "{}"))))
        // Loads, but one node more can be reached without wood
        val changed = shipped.replaceFirst(Regex(""""${ResourceTag.WOOD.key}"\s*]"""), """"wood", "stone"]""")
        assertEquals(1, treeCheck(listOf(file("changed", changed))))
        assertEquals(1, treeCheck(listOf(File(folder, "none.json").path)))
        assertEquals(2, treeCheck(listOf("a", "b")))
    }

    private fun file(name: String, text: String) = File(folder, "$name.json").apply { writeText(text) }.path
}
