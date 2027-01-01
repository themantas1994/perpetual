package game.perpetual.core.nature

import com.sun.management.ThreadMXBean
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * A tick may allocate 200 KB for all systems together (spec 9.8). Here 10,000 people live among 12,000 animals, on so little land
 * that nearly everyone has an animal near, and hungry wolves attack.
 */
class NatureAllocationTest {
    private object NoSigns : Signs {
        override fun raise(tile: TileIndex, phenomenon: Int) = Unit

        override fun near(tile: TileIndex): Long = 0

        override fun roll(tick: Tick) = Unit
    }

    /** Keeps no list, which would be counted. */
    private class Quiet(base: FakeContext) : SimContext by base {
        override val signs: Signs = NoSigns
    }

    private class Days(val bytes: Long, val asked: Int, val attacks: Int)

    /** Averages of 30 days. Everyone knows arms if [know], and each [armed]th person has some now, nobody if it is 0. */
    private fun days(know: Boolean, armed: Int = 0): Days {
        val s = natureState(96, armedTree) { lakeRow(48) }
        // Ids past 127, which Java does not keep ready made
        s.nextId = 100_000
        val land = (0 until s.world.tiles).filter { s.world.water[it] == 0.toByte() }
        repeat(10_000) { n -> s.addPerson(land[n * 37 % land.size]) { if (know) known[it * 6] = 1L } }
        // Wolves that find none of their prey
        s.animalSpecies[WOLF].eatsAnimals = intArrayOf(CAT)
        repeat(12_000) { n -> s.place(if (n % 6 == 0) WOLF else DEER, land[n * 53 % land.size]) { female[it] = false } }

        var asked = 0
        val system = NatureSystem { _, slot, _, _ ->
            asked++
            if (armed > 0 && slot % armed == 0) 1f else 0f
        }
        val ctx = Quiet(makeContext(state = s))
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        var attacks = 0

        fun day(): Long {
            s.humans.health.fill(100f)
            s.humans.wound.fill(0f)
            s.animals.health.fill(100f, 0, s.animals.count)
            s.animals.energy.fill(35f, 0, s.animals.count)
            s.growAll(GRASS, 60)
            val before = counter.getThreadAllocatedBytes(thread)
            system.update(s, ctx)
            val used = counter.getThreadAllocatedBytes(thread) - before
            attacks += s.events.count { it.kind == EventKind.INJURY }
            s.events.clear()
            s.tick++
            return used
        }
        repeat(30) { day() }
        asked = 0
        attacks = 0
        var total = 0L
        repeat(30) { total += day() }
        assertEquals(12_000, s.animals.count)
        println("Nature: ${total / 30} bytes and ${asked / 30} questions about arms a day")
        return Days(total / 30, asked / 30, attacks)
    }

    @Test
    fun `a day among people without arms allocates little`() {
        val days = days(know = false)
        assertEquals(0, days.asked)
        assertTrue(days.attacks > 0, "no attack")
        assertTrue(days.bytes < 15_000) { "${days.bytes} bytes a day" }
    }

    @Test
    fun `a day among people of whom half are armed allocates little`() {
        val days = days(know = true, armed = 2)
        assertTrue(days.asked > 1_000) { "only ${days.asked} questions" }
        assertTrue(days.attacks > 0, "no attack")
        assertTrue(days.bytes < 15_000) { "${days.bytes} bytes a day" }
    }

    @Test
    fun `a day among people who know arms and can have none allocates little`() {
        val days = days(know = true)
        assertTrue(days.asked > 5_000) { "only ${days.asked} questions" }
        assertTrue(days.attacks > 0, "no attack")
        assertTrue(days.bytes < 15_000) { "${days.bytes} bytes a day" }
    }
}
