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
import game.perpetual.core.save.loaded
import game.perpetual.core.save.save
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
        // The same village; only the seed of the run differs
        val a = village(seed = 7)
        val b = village(seed = 7)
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

    @Test
    fun `a save and load between a death and the next tick changes nothing`() {
        fun killOne(state: SimState): Int {
            val id = state.humans.id[0]
            val slot = state.humans.slotOf(id)
            state.events += SimEvent(3, EventKind.DEATH, actor = id, tile = state.humans.tile[slot], tag = "AGE", actorName = "Old")
            state.humans.remove(slot)
            state.tick = 3
            return id
        }
        val straight = village(seed = 7)
        val saved = village(seed = 7)
        val dead = killOne(straight)
        killOne(saved)
        val survivor = straight.minds.getValue(dead).bonds.first().other
        val loadedState = loaded(save(saved), saved.tree).state

        MemorySystem().update(straight, makeContext(7, straight))
        MemorySystem().update(loadedState, makeContext(7, loadedState))

        assertEquals(stateHash(straight), stateHash(loadedState))
        assertTrue(straight.minds.getValue(survivor).memories.any { it.kind == EventKind.DEATH && it.other == dead })
        assertTrue(!loadedState.minds.containsKey(dead))
    }

    /**
     * Ten thousand people with 16 bonds each, mostly inside their settlement, and 100 memories each; one dies every tick and a new
     * adult takes their place. Prints what it measured. The budget (9.8) is judged from the print: this machine is shared and is
     * not a phone.
     */
    @Test
    fun `10,000 people in 170 settlements allocate little each tick, measured here, not on a phone`() = measure(villages = 170)

    @Test
    fun `10,000 people in one settlement allocate little each tick, measured here, not on a phone`() = measure(villages = 1)

    private fun measure(villages: Int) {
        val people = 10_000
        val state = makeState(side = 256)
        val rng = createRng(3, Stream.BEHAVIOUR)
        for (t in 0 until villages) state.addSettlement(t + 1)
        fun newcomer(village: Int): Int {
            val id = state.person(
                sex = if (rng.chance(0.5f)) Sex.F else Sex.M,
                tile = rng.int(state.world.tiles),
                settlement = 1 + village,
                ageYears = 18 + rng.int(25),
            )
            // Born on a day of their own, so that about 27 people fade each tick
            state.humans.bornTick[state.slot(id)] -= rng.int(365)
            val memories = state.mindOf(id).memories
            repeat(100) { memories += memoryOf(0, weight = rng.float() * 100f, feeling = rng.int(200) - 100) }
            return id
        }
        val ids = IntArray(people) { newcomer(it % villages) }

        // Seven neighbours each way in the settlement and one each way in the whole world: 16 bonds
        fun link(a: Int, b: Int) {
            if (a != b && state.mindOf(a).bonds.none { it.other == b }) state.bond(a, b, BondKind.FRIEND, rng.float() * 60f)
        }
        for (v in 0 until villages) {
            val members = ids.filterIndexed { i, _ -> i % villages == v }
            for (i in members.indices) for (k in 1..7) link(members[i], members[(i + k) % members.size])
        }
        for (i in ids.indices) link(ids[i], ids[(i + 4999) % people])
        assertEquals(people * 16, state.minds.values.sumOf { it.bonds.size })

        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val system = MemorySystem()
        val context = makeContext(3, state)
        val warmUp = 240
        val times = LongArray(160)
        var allocated = 0L
        for (t in 1..warmUp + times.size) {
            state.tick = t
            val slot = rng.int(state.humans.count)
            val dead = state.humans.id[slot]
            val village = state.humans.settlement[slot] - 1
            state.events += SimEvent(t, EventKind.DEATH, actor = dead, tile = state.humans.tile[slot], tag = "AGE", actorName = "Old")
            state.humans.remove(slot)

            val bytes = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            system.update(state, context)
            val time = bean.currentThreadCpuTime - start
            val used = bean.currentThreadAllocatedBytes - bytes
            if (t > warmUp) {
                times[t - warmUp - 1] = time
                allocated += used
            }
            state.events.clear()
            newcomer(village)
        }
        val mean = times.average() / 1_000_000.0
        times.sort()
        val median = times[times.size / 2] / 1_000_000.0
        val perTick = allocated / times.size
        println(
            (
                "MemorySystem, 10,000 people, %d settlement(s), JVM on this machine, not a phone: thread CPU time a tick: " +
                    "mean %.3f ms, median %.3f ms, max %.3f ms; allocated %d bytes a tick"
                )
                .format(villages, mean, median, times.last() / 1_000_000.0, perTick),
        )
        assertEquals(people, state.humans.count)
        assertTrue(perTick <= 50 * 1024, "$perTick bytes allocated a tick")
        // A loose guard against a change of order of magnitude; the budget is measured on a phone (C2)
        assertTrue(mean <= 33.0, "mean $mean ms is over a whole tick")
    }
}
