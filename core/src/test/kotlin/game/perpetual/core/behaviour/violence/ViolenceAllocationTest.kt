package game.perpetual.core.behaviour

import com.sun.management.ThreadMXBean
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/** A tick may allocate 200 KB for all systems together (spec 9.8). Here 10,000 people quarrel, fight and raid. */
class ViolenceAllocationTest {
    /** The game's own bonds, and arms in place of B2. Neither this nor [Quiet] keeps a list, which would be counted. */
    private object Arms : ViolenceParts by BuiltViolenceParts {
        override fun armsEffect(s: SimState, slot: Int, ctx: SimContext): Float = 1f
    }

    private object NoSigns : Signs {
        override fun raise(tile: TileIndex, phenomenon: Int) = Unit

        override fun near(tile: TileIndex): Long = 0

        override fun roll(tick: Tick) = Unit
    }

    private class Quiet(base: FakeContext) : SimContext by base {
        override val signs: Signs = NoSigns
    }

    private fun bytesADay(towns: Int): Pair<Long, Int> {
        val s = makeState(side = 192, tree = violenceTree)
        // Ids past 127, which Java does not keep ready made
        s.nextId = 100_000
        val homes = List(towns) { s.addTown(1_000 + it, home = (it / 23) * 8 * 192 + (it % 23) * 8) }
        for ((i, town) in homes.withIndex()) {
            if (i % 2 == 1) town.stock[Good.FOOD.ordinal] = 1_000f
            town.trust[1_000 + (i + 1) % towns] = 5f
        }
        val h = s.humans
        repeat(10_000) {
            val town = homes[it % towns]
            val slot = s.addMembers(town, 1).single()
            h.needs[slot * 5 + Need.HUNGER.ordinal] = if (it % towns % 2 == 0) 80f else 10f
            // A quarter know how to throw
            if (it % 4 == 0) h.known[slot * 6] = 1L shl 2
        }
        val ctx = Quiet(makeContext(state = s))
        val system = ViolenceSystem(Arms)
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        var fights = 0

        fun day(): Long {
            h.health.fill(100f)
            s.tick++
            val before = counter.getThreadAllocatedBytes(thread)
            system.update(s, ctx)
            val used = counter.getThreadAllocatedBytes(thread) - before
            fights += s.events.size / 2
            s.events.clear()
            return used
        }
        repeat(30) { day() }
        var total = 0L
        repeat(30) { total += day() }
        return total / 30 to fights
    }

    @Test
    fun `one town of 10,000 allocates little`() {
        val (used, fights) = bytesADay(1)
        assertTrue(fights > 0, "no fight")
        assertTrue(used < 10_000) { "$used bytes a day" }
    }

    @Test
    fun `500 towns, half of them hungry, allocate little`() {
        val (used, fights) = bytesADay(500)
        assertTrue(fights > 0, "no fight")
        assertTrue(used < 10_000) { "$used bytes a day" }
    }
}
