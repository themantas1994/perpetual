package game.perpetual.core.perpetual

import com.sun.management.ThreadMXBean
import game.perpetual.core.contracts.Limits
import game.perpetual.core.humans.calmState
import game.perpetual.core.humans.person
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/** A tick may allocate 200 KB for all systems together (spec 9.8). What other systems ask of this module each day is here. */
class PerpetualAllocationTest {
    @Test
    fun `a day of 10,000 Perpetuals allocates little`() {
        val town = Town(s = calmState(side = 64))
        val s = town.s
        // Ids past 127, which Java does not keep ready made
        s.nextId = 100_000
        repeat(Limits.MAX_HUMANS) {
            val id = s.person(tile = it % s.world.tiles)
            town.perpetual(id)
            val memories = s.minds.getValue(id).memories
            for (m in 0 until 50) memories += memory(m, (it + m * 37) % s.world.tiles, m - 20)
        }
        repeat(100) { s.soulQueue.addLast(s.souls[it].id) }
        val node = s.tree.nodes[1]
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        var seen = 0

        fun day(): Long {
            val before = counter.getThreadAllocatedBytes(thread)
            town.perpetualDay()
            for (slot in 0 until s.humans.count) {
                if (bodyCan(s, slot, node)) seen++
                if (dreamHome(s, s.humans.id[slot]) >= 0) seen++
            }
            repeat(100) { releaseSoul(s, claimSoul(s)) }
            return counter.getThreadAllocatedBytes(thread) - before
        }
        repeat(20) { day() }
        var total = 0L
        repeat(20) { total += day() }
        val perDay = total / 20

        println("perpetual: $perDay bytes a day at 10,000 Perpetuals")
        assertTrue(seen > 0)
        assertTrue(perDay < 20_000) { "$perDay bytes a day" }
    }
}
