package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.humans.MemorySystem
import game.perpetual.core.humans.remember
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/** Whole runs of the memory system: the same seed gives the same state, and the cost with 10,000 people. */
class MemoryRunsTest {
    /** A small village with bonds, memories, a birth, a death and a disaster, so that every part runs. */
    private fun village(seed: Long): SimState {
        val state = makeState(side = 32)
        val rng = createRng(seed, Stream.BEHAVIOUR)
        for (t in 0 until 4) state.addSettlement(t + 1)
        val ids = ArrayList<Int>()
        for (i in 0 until 120) {
            val tile = rng.int(state.world.tiles)
            ids += state.person(
                sex = if (rng.chance(0.5f)) Sex.F else Sex.M,
                tile = tile,
                settlement = 1 + i % 4,
                ageYears = 18 + rng.int(20),
            )
        }
        for (id in ids) {
            repeat(10) {
                val other = ids[rng.int(ids.size)]
                if (other != id && state.mindOf(id).bonds.none { b -> b.other == other }) {
                    state.bond(id, other, BondKind.FRIEND, rng.float() * 60f)
                }
            }
            repeat(100) { remember(state, id, memoryOf(0, weight = rng.float() * 100f, feeling = rng.int(200) - 100)) }
        }
        state.events += SimEvent(0, EventKind.DEATH, actor = 99_999, tile = 40, tag = "AGE", actorName = "Old")
        state.events += SimEvent(0, EventKind.DISASTER, other = 5, tile = 100, tag = "FLOOD")
        return state
    }

    @Test
    fun `the same seed and events give the same state, tick after tick`() {
        val a = village(seed = 7)
        val b = village(seed = 7)
        val system = MemorySystem()
        val contextA = makeContext(7, a)
        val contextB = makeContext(7, b)
        for (t in 0 until 400) {
            a.tick = t
            b.tick = t
            system.update(a, contextA)
            system.update(b, contextB)
            a.events.clear()
            b.events.clear()
            assertEquals(stateHash(a), stateHash(b), "tick $t")
        }
    }

    @Test
    fun `a different seed gives a different state`() {
        val a = village(seed = 7)
        val b = village(seed = 8)
        val system = MemorySystem()
        val contextA = makeContext(7, a)
        val contextB = makeContext(8, b)
        for (t in 0 until 50) {
            a.tick = t
            b.tick = t
            system.update(a, contextA)
            system.update(b, contextB)
        }
        assertTrue(stateHash(a) != stateHash(b))
    }

    /** Ten thousand people in villages of 60, with bonds and 100 memories each. Prints what it measured. */
    @Test
    fun `10,000 people take a small share of the tick, measured here, not on a phone`() {
        val state = makeState(side = 256)
        val rng = createRng(3, Stream.BEHAVIOUR)
        val villages = 170
        for (t in 0 until villages) state.addSettlement(t + 1)
        val ids = IntArray(10_000)
        for (i in ids.indices) {
            ids[i] = state.person(
                sex = if (i % 2 == 0) Sex.F else Sex.M,
                tile = rng.int(state.world.tiles),
                settlement = 1 + i % villages,
                ageYears = 18 + rng.int(25),
            )
        }
        for (id in ids) {
            repeat(10) {
                val other = ids[rng.int(ids.size)]
                if (other != id && state.mindOf(id).bonds.none { b -> b.other == other }) {
                    state.bond(id, other, BondKind.FRIEND, rng.float() * 60f)
                }
            }
            repeat(100) { remember(state, id, memoryOf(0, weight = rng.float() * 100f, feeling = rng.int(200) - 100)) }
        }

        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val system = MemorySystem()
        val context = makeContext(3, state)
        // Warm-up, so that the measured ticks run as the JVM settles them
        for (t in 1..60) {
            state.tick = t
            system.update(state, context)
        }
        val times = LongArray(60)
        var allocated = 0L
        for (t in times.indices) {
            state.tick = 61 + t
            val before = bean.currentThreadAllocatedBytes
            val start = System.nanoTime()
            system.update(state, context)
            times[t] = System.nanoTime() - start
            allocated += bean.currentThreadAllocatedBytes - before
        }
        times.sort()
        val median = times[times.size / 2] / 1_000_000.0
        val perTick = allocated / times.size
        println(
            "MemorySystem, 10,000 people, JVM on this machine: median %.3f ms, max %.3f ms, allocated %d bytes a tick"
                .format(median, times.last() / 1_000_000.0, perTick),
        )
        // A guard against a change of order of magnitude only. This machine is shared, and the budget is measured elsewhere (C2).
        assertTrue(median < 200.0, "median $median ms is far over a whole tick")
    }
}
