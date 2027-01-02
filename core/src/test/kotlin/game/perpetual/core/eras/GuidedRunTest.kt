package game.perpetual.core.eras

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Stage 5 of spec 12.6: a guided run, in which the test supplies exposures and resources, reaches all nodes of the tree. It runs the
 * game's own simulation on the [Lab] land with a few scholars; what the [Guide] does for them is all that the test adds.
 */
class GuidedRunTest {
    private val tree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    @Test
    fun `stage 5 a guided run reaches every node of the tree`() {
        val lab = Lab(tree)
        val guide = Guide(lab)
        val s = lab.state
        var days = 0
        while (days < DAYS && s.firstKnown.any { it < 0 }) {
            guide.beforeTick()
            lab.simulation.step()
            days++
        }
        report(guide, days)
        val unreached = tree.nodes.filter { s.firstKnown[it.index] < 0 }
        assertEquals(emptyList<String>(), unreached.map { it.id }) {
            unreached.joinToString("\n", prefix = "Not reached in $days days:\n") { "${it.id}: ${guide.why(it)}" }
        }
        // Each was found out by DiscoverySystem, which alone tells of a discovery, and none was a gift
        assertEquals(tree.nodes.map { it.id }.toSet(), s.chronicle.filter { it.kind == EventKind.DISCOVERY }.map { it.tag }.toSet())
        assertEquals(0, s.chronicle.count { it.kind == EventKind.GIFT })
        // Every action whose days a node counts was really done, not only written down
        assertEquals(emptyList<String>(), guide.neverDone())
    }

    private fun report(guide: Guide, days: Int) {
        println("Guided run: ${guide.scholars.size} scholars, $days days, ${tree.nodes.size} nodes in the tree")
        println(
            "Days of ${guide.askedDeeds} counted actions: ${guide.realDeeds.sum()} done by the game, " +
                "${guide.suppliedDeeds.sum()} written on top",
        )
        println("Counters the game never counted: " + Counter.entries.filter { guide.realCounts[it.ordinal] == 0L })
        println("Phenomena raised by the test: ${guide.suppliedPhenomena.count { it }} of ${tree.phenomena.size}")
        println("Nodes a scholar was made to forget, to go an old way: ${guide.forgotten}")
    }

    private companion object {
        /** Well over what it takes, which is about 3,000 days, so that a change of rates does not end the run early. */
        const val DAYS = 20_000
    }
}
