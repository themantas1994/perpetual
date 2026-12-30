package game.perpetual.core.humans

import com.sun.management.ThreadMXBean
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/** A tick may allocate 200 KB for all systems together (spec 9.8). Here 10,000 people live through an epidemic. */
class DiseaseAllocationTest {
    private val tree = TechTree(
        fixtureTree.nodes,
        fixtureTree.actions + ActionDef(6, "milk", Purpose.FOOD, Mode.HERD, tier = 1, givenBy = 0),
        fixtureTree.phenomena,
        2,
    )

    private fun world(towns: Int): SimState {
        val s = makeState(side = 192, tree = tree)
        // Ids past 127, which Java does not keep ready made
        s.nextId = 100_000
        s.world.bodies += WaterBody(1, "Pool", WaterKind.LAKE, 0f, 4f, 0f, 0f)
        val homes = List(towns) { s.addTown(1_000 + it, home = (it / 23) * 8 * 192 + (it % 23) * 8) }
        for (town in homes) s.world.water[town.home + 2] = 1
        val slots = homes.map { ArrayList<Int>() }
        repeat(10_000) { slots[it % towns] += s.addMembers(homes[it % towns], 1).single() }
        repeat(2_000) {
            val slot = s.animals.add(200_000 + it)
            s.animals.tile[slot] = homes[it % towns].home
            if (it % 2 == 0) s.animals.species[slot] = 7 else s.animals.owner[slot] = homes[it % towns].id
        }
        return s
    }

    private fun bytesADay(towns: Int): Long {
        val s = world(towns)
        for (k in 0 until 8) s.addStrain(k, route = Route.entries[k % 4], spread = 0.05f, days = 60)
        val ctx = makeContext(state = s)
        val system = DiseaseSystem()
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        val h = s.humans

        fun day(): Long {
            // The same epidemic every day: a fifth sick, the others open to it
            h.health.fill(100f)
            h.immuneUntil.fill(0)
            h.infectionDays.fill(0)
            for (slot in 0 until h.count) h.infection[slot] = if (slot % 5 == 0) (slot / 5 % 8).toByte() else -1
            s.tick++
            val before = counter.getThreadAllocatedBytes(thread)
            system.update(s, ctx)
            val used = counter.getThreadAllocatedBytes(thread) - before
            assertEquals(8, s.strains.count { it != null })
            s.events.clear()
            return used
        }
        repeat(30) { day() }
        var total = 0L
        repeat(30) { total += day() }
        assertTrue(s.settlements.count { it.epidemicSince >= 0 } > 0, "no epidemic")
        return total / 30
    }

    @Test
    fun `an epidemic in one town of 10,000 allocates little`() {
        val used = bytesADay(1)
        assertTrue(used < 10_000) { "$used bytes a day" }
    }

    @Test
    fun `an epidemic in 500 towns allocates little`() {
        val used = bytesADay(500)
        assertTrue(used < 10_000) { "$used bytes a day" }
    }
}
