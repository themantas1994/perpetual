package game.perpetual.core.behaviour

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.build
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * 10,000 people and 20,000 animals on the largest map (spec 12.5), choosing, walking and working with the rules of the game. Each
 * person knows 100 nodes or the whole tree and remembers 40 things.
 *
 * Times are the processor time of this thread, and are given in steps of the first speed gate too, run here in the same process: a
 * machine that is slower or busy makes both longer. One step of the gate is 1.43 ms on the owner's phone.
 */
class PeopleSpeedTest {
    private class Quiet : Signs {
        override fun raise(tile: TileIndex, phenomenon: Int) = Unit

        override fun near(tile: TileIndex): Long = 0

        override fun roll(tick: Tick) = Unit
    }

    private class Context(override val events: MutableList<SimEvent>) : SimContext {
        override val signs = Quiet()
        override val resources = DistanceResourceIndex()
        private val streams = Stream.entries.map { createRng(1, it) }

        override fun rng(stream: Stream) = streams[stream.ordinal]
    }

    private val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    /** The median milliseconds of one step of the speed gate. */
    private fun gate(): Double {
        val simulation = SpeedGate.simulation()
        repeat(40) { simulation.step() }
        val times = DoubleArray(60) {
            val start = bean.currentThreadCpuTime
            simulation.step()
            (bean.currentThreadCpuTime - start) / 1e6
        }
        times.sort()
        return times[times.size / 2]
    }

    /** Median and worst milliseconds of processor time of a day, and the bytes it allocates. */
    private fun measure(s: SimState): Triple<Double, Double, Long> {
        val ctx = Context(s.events)
        ctx.resources.rebuild(s)
        val behaviour = BehaviourSystem(lifeModes + craftModes)
        val settlements = SettlementSystem()
        val times = ArrayList<Double>()
        var bytes = 0L
        repeat(WARM + MEASURED) { day ->
            val from = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            behaviour.update(s, ctx)
            settlements.update(s, ctx)
            val end = bean.currentThreadCpuTime
            if (day >= WARM) {
                times += (end - start) / 1e6
                bytes += bean.currentThreadAllocatedBytes - from
            }
            val h = s.humans
            for (slot in 0 until h.count) {
                h.need(slot, Need.HUNGER, minOf(100f, h.need(slot, Need.HUNGER) + 14f))
                h.need(slot, Need.THIRST, minOf(100f, h.need(slot, Need.THIRST) + 34f))
                if (h.health[slot] <= 0f) h.health[slot] = 50f
            }
            for (town in s.settlements) town.stock[Good.FOOD.ordinal] = maxOf(town.stock[Good.FOOD.ordinal], 60_000f / s.settlements.size)
            s.events.clear()
            s.tick++
        }
        times.sort()
        return Triple(times[times.size / 2], times.last(), bytes / MEASURED)
    }

    @Test
    fun `a day of 10,000 people takes a few milliseconds and hardly allocates`() {
        val step = gate()
        val faults = ArrayList<String>()
        for (nodes in intArrayOf(100, 323)) {
            for (towns in intArrayOf(170, 5)) {
                val (median, worst, bytes) = measure(crowd(towns, nodes))
                println(
                    "%d nodes, %d settlements: median %.1f ms = %.1f gates of %.2f ms, worst %.1f ms, %,d bytes a day"
                        .format(nodes, towns, median, median / step, step, worst, bytes),
                )
                if (median >= MOST_MS) faults += "$nodes nodes, $towns settlements: $median ms"
                if (bytes >= MOST_BYTES) faults += "$nodes nodes, $towns settlements: $bytes bytes"
            }
        }
        assertTrue(faults.isEmpty(), faults.joinToString())
    }

    private companion object {
        const val WARM = 90
        const val MEASURED = 60

        /** A guard against a fault of another order, not an aim: a phone is slower than this computer, which may be busy. */
        const val MOST_MS = 60.0
        const val MOST_BYTES = 150_000
    }
}
