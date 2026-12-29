package game.perpetual.core.humans

import com.sun.management.ThreadMXBean
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tol
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * A tick may allocate 200 KB for all systems together (spec 9.8). Here is the worst day of the lifecycle that repeats: everyone
 * at home in the heat, in many settlements, with healers asked about the old and couples who could have a child.
 */
class AllocationTest {
    /** Stands in for B2 without allocating, so that only the system's own bytes are counted. */
    private class Quiet : TestCalls() {
        override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext) = false

        override fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext) = 1f
    }

    @Test
    fun `a day of 8,000 people in the heat allocates little`() {
        val life = Life(calmState(side = 64, tree = treeOf("chill" to Mode.PRESERVE, "treatHerbs" to Mode.TREAT)), Quiet())
        val s = life.s
        // Ids past 127, which Java does not keep ready made
        s.nextId = 100_000
        val towns = List(200) { s.addSettlement(home = it * 17) }
        for (town in towns) s.addHome(town.home)
        val ids = IntArray(8_000) {
            val town = towns[it / 2 % towns.size]
            // Every tenth couple is old enough that the healers are asked about them
            val age = if (it % 20 < 2) 105 else 25
            s.person(if (it % 2 == 0) Sex.F else Sex.M, age, town.id, town.home)
        }
        for (i in ids.indices step 2) s.bond(ids[i], ids[i + 1])
        val h = s.humans
        for (i in 0 until h.count) {
            h.home[i] = h.tile[i]
            h.known[i * 6] = 3L
            h.tolerance[i * 5 + Tol.WARMTH_MAX.ordinal] = 1f
            h.maxAgeYears[i] = 132f
        }
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id

        fun day(): Long {
            for (i in 0 until h.count) {
                h.needs.fill(0f, i * 5, i * 5 + 5)
                h.health[i] = 100f
            }
            val before = counter.getThreadAllocatedBytes(thread)
            life.system.update(s, life.ctx)
            val used = counter.getThreadAllocatedBytes(thread) - before
            s.events.clear()
            s.tick++
            return used
        }
        repeat(30) { day() }
        var total = 0L
        repeat(30) { total += day() }
        val perDay = total / 30
        assertTrue(perDay < 40_000) { "$perDay bytes a day" }
    }
}
