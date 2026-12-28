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
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.knowledge.TreeError
import game.perpetual.core.knowledge.TreeLoader
import java.io.File
import java.io.IOException

/** One line of the reach table of spec 6.2: [count] nodes are reachable when the world has none of [missing]. */
internal class Reach(val name: String, val missing: List<ResourceTag>, val count: Int)

private fun without(tag: ResourceTag, count: Int) = Reach(tag.key, listOf(tag), count)

/** The table of spec 6.2. A change to the tree that moves a count changes the table and this list together. */
internal val reachTable: List<Reach> = listOf(
    without(COPPER, 245),
    without(TIN, 322),
    without(LEAD, 322),
    without(PRECIOUS_METAL, 297),
    without(IRON, 216),
    without(LODESTONE, 247),
    without(SULFUR, 315),
    without(SALTPETRE, 319),
    without(BAUXITE, 310),
    without(URANIUM, 314),
    without(COAL, 305),
    without(OIL, 295),
    without(WOOD, 89),
    without(SHARP_STONE, 45),
    without(TAME_ANIMAL, 304),
    without(RIVER, 316),
    without(CLAY, 142),
    Reach(
        "all twelve deposits",
        listOf(COPPER, TIN, LEAD, IRON, PRECIOUS_METAL, LODESTONE, SULFUR, SALTPETRE, COAL, OIL, BAUXITE, URANIUM),
        177,
    ),
)

/**
 * How many nodes can be reached when the world never supplies any of [missing] and supplies every other tag. Distance, time, chance
 * and exposures are left out, as in spec 6.2.
 */
internal fun reachable(tree: TechTree, vararg missing: ResourceTag): Int {
    val gone = missing.fold(0) { mask, tag -> mask or (1 shl tag.ordinal) }
    val reached = BooleanArray(tree.nodes.size)
    var count = 0
    do {
        val before = count
        for (node in tree.nodes) {
            if (reached[node.index]) continue
            val open = node.needs.all { group -> group and gone.inv() != 0 } &&
                node.knowledge.all { reached[it] } &&
                node.knowledgeAny.all { group -> group.any { reached[it] } }
            if (open) {
                reached[node.index] = true
                count++
            }
        }
    } while (count > before)
    return count
}

/**
 * Checks the shipped tech tree, or the file named in [args]: the rules of spec 5.1, every node reachable when all resources exist,
 * and the reach counts of spec 6.2.
 */
fun treeCheck(args: List<String>): Int {
    if (args.size > 1) {
        System.err.println("Usage: treecheck [file]")
        return 2
    }
    val tree = try {
        val path = args.firstOrNull()
        val text = if (path == null) TreeLoader::class.java.getResource("/tech-tree.json")!!.readText() else File(path).readText()
        TreeLoader.load(text)
    } catch (e: IOException) {
        System.err.println("Cannot read the tech tree: ${e.message}")
        return 1
    } catch (e: TreeError) {
        System.err.println("The tech tree is refused. ${e.message}")
        return 1
    }
    println("Version ${tree.version}: ${tree.nodes.size} nodes, ${tree.actions.size} actions")

    var faults = 0
    fun check(name: String, count: Int, expected: Int) {
        if (count == expected) {
            println("  $name: $count")
        } else {
            faults++
            System.err.println("  $name: $count, expected $expected")
        }
    }
    check("reachable with every resource", reachable(tree), tree.nodes.size)
    println("Reachable when missing from the whole world:")
    for (line in reachTable) check(line.name, reachable(tree, *line.missing.toTypedArray()), line.count)
    return if (faults == 0) 0 else 1
}
