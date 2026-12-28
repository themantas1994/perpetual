package game.perpetual.core.engine

import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.math.max

private fun simulation(state: SimState, resources: ResourceIndex = FakeResources()) =
    Simulation(state, listOf(StandInPeople()), emptyList(), FakeSigns(), resources, strict = true)

private fun SimState.need(slot: Int, need: Need) = humans.needs[slot * 5 + need.ordinal]

class SpeedGateTest {
    @Test
    fun `the gate has 10,000 people on the land of the largest world`() {
        val state = SpeedGate.state()

        assertEquals(256, state.world.side)
        assertEquals(10_000, state.humans.count)
        assertEquals(10_000, state.humans.id.toSet().size)
        assertTrue((0 until state.humans.count).all { state.world.water[state.humans.tile[it]].toInt() == 0 })
        assertTrue(state.world.water.any { it.toInt() != 0 }, "there is no water to walk round")
        assertTrue(state.nextId > state.humans.id.max())
    }

    @Test
    fun `stand-in people walk up to 4 tiles a day and never onto water`() {
        val state = SpeedGate.state(64, 300)
        val sim = simulation(state)
        var moved = 0
        repeat(100) {
            val before = state.humans.tile.copyOf(300)
            sim.step()
            for (i in 0 until 300) {
                val from = before[i]
                val to = state.humans.tile[i]
                assertTrue(max(abs(from % 64 - to % 64), abs(from / 64 - to / 64)) <= 4, "from $from to $to")
                assertEquals(0, state.world.water[to].toInt())
                if (from != to) moved++
            }
        }
        assertTrue(moved > 20_000, "only $moved of 30,000 days had a move")
    }

    @Test
    fun `each stand-in person looks up one tag a day`() {
        var looks = 0
        val resources = object : ResourceIndex by FakeResources() {
            override fun distance(tag: ResourceTag, tile: TileIndex): Int {
                looks++
                return 255
            }
        }
        val sim = simulation(SpeedGate.state(32, 100), resources)

        repeat(3) { sim.step() }

        assertEquals(300, looks)
    }

    @Test
    fun `stand-in people drink and eat where the tag is near, and otherwise their needs rise`() {
        val dry = SpeedGate.state(32, 50)
        val wet = SpeedGate.state(32, 50)
        val near = FakeResources().apply {
            distances[ResourceTag.FRESH_WATER] = 1
            distances[ResourceTag.EDIBLE] = 1
        }
        val alone = simulation(dry)
        val served = simulation(wet, near)

        repeat(20) {
            alone.step()
            served.step()
        }

        for (i in 0 until 50) {
            assertEquals(100f, dry.need(i, Need.THIRST))
            assertEquals(100f, dry.need(i, Need.HUNGER))
            assertTrue(wet.need(i, Need.THIRST) < 100f)
            assertTrue(wet.need(i, Need.HUNGER) < 100f)
        }
        assertTrue((0 until 50).any { wet.need(it, Need.THIRST) == 0f })
        assertTrue((0 until 50).any { wet.need(it, Need.HUNGER) == 0f })
    }

    @Test
    fun `the same seed gives the same run`() {
        fun play(seed: Long) = SpeedGate.state(32, 100, seed).also { state ->
            val sim = simulation(state)
            repeat(50) { sim.step() }
        }

        assertEquals(stateHash(play(1)), stateHash(play(1)))
        assertNotEquals(stateHash(play(1)), stateHash(play(2)))
    }

    /** Spec 9.8: the benchmark fails at over 200 KB a tick. Here without a phone, and without the state check of every 30th. */
    @Test
    fun `a tick of the engine and the stand-in people allocates almost nothing`() {
        val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val sim = simulation(SpeedGate.state())
        repeat(40) { sim.step() }

        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        repeat(60) { sim.step() }
        val perTick = (threads.getThreadAllocatedBytes(id) - before) / 60

        assertTrue(perTick < 200_000, "$perTick bytes a tick")
    }

    @Test
    fun `the gate runs with the real world rules and resource index`() {
        val sim = SpeedGate.simulation(SpeedGate.state(32, 100), strict = true)

        repeat(40) { sim.step() }
    }
}
