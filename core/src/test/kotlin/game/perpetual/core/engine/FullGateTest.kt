package game.perpetual.core.engine

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The scenario `full` of spec 12.5. Making the world takes seconds, so one test looks at all of it. */
class FullGateTest {
    private val tree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    private fun SimState.nodesOf(slot: Int): Int = (0 until 6).sumOf { humans.known[slot * 6 + it].countOneBits() }

    @Test
    fun `the full world has all that the gate asks for, keeps to the rules and stays full`() {
        val progress = ArrayList<Float>()
        val s = FullGate.state(tree, onProgress = progress::add)
        val h = s.humans

        assertEquals(256, s.world.side)
        assertEquals(10_000, h.count)
        assertEquals(20_000, s.animals.count)
        assertTrue((0 until h.count).all { s.nodesOf(it) == 100 }, "each knows 100 nodes")
        assertEquals(h.count, (0 until h.count).map { h.name[it] }.toSet().size, "names")
        assertEquals(h.count, s.minds.size)
        assertTrue(s.minds.values.all { it.memories.size == Limits.ORDINARY_MEMORIES })
        // Those who fill up the last places have come alone
        assertTrue(s.minds.values.count { it.bonds.isNotEmpty() } > 9_900)
        val sizes = s.settlements.map { town -> (0 until h.count).count { h.settlement[it] == town.id } }
        assertEquals(60, sizes.size)
        assertTrue(sizes.max() in 900..1_200 && sizes.min() in 40..60, "sizes $sizes")
        assertTrue(s.world.siteType.any { it.toInt() == SiteType.FIELD.ordinal })
        assertEquals(1f, progress.last(), 0.05f)
        assertEquals(progress.sorted(), progress)

        // Strict: a value out of range stops it
        val simulation = FullGate.simulation(s, strict = true)
        var deaths = 0
        repeat(61) {
            simulation.step()
            assertEquals(Limits.MAX_HUMANS, h.count + s.unborn, "day ${s.tick}")
            assertTrue(h.count > 9_900 && s.animals.count == Limits.MAX_ANIMALS, "day ${s.tick}: ${h.count} people")
        }
        for (year in s.years) deaths += year.deaths.sum()
        assertTrue(deaths > 0, "nobody was replaced")
        assertTrue(s.chronicle.none { it.kind == EventKind.WORLD_EMPTY })

        val again = FullGate.state(tree)
        val second = FullGate.simulation(again, strict = true)
        repeat(61) { second.step() }
        assertEquals(stateHash(s), stateHash(again), "the same seed gives the same run")
    }
}
