package game.perpetual.core.save

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.Test

/** T-ENG-2: 500 ticks, save, load, 500 ticks equals 1,000 ticks. */
class SaveReplayTest {
    @Test
    fun `a world that was saved and loaded goes on as if it had not been`() {
        val missing = runCatching { simulation(world()).step() }.exceptionOrNull() is NotImplementedError
        assumeFalse(missing, "T-ENG-2 waits for Simulation (assignment A1)")

        val straight = world()
        val without = simulation(straight).apply { repeat(1_000) { step() } }

        val half = world()
        val first = simulation(half).apply { repeat(500) { step() } }
        val result = loaded(save(half, first.rngStates()), half.tree)
        val second = simulation(result.state, result.rng).apply { repeat(500) { step() } }

        assertEquals(1_000, result.state.tick)
        assertEquals(stateHash(straight), stateHash(result.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
    }

    private fun world(): SimState = makeState().apply {
        repeat(20) { makeHuman() }
        repeat(20) { animals.health[animals.add(nextId++)] = 50f }
    }

    private fun simulation(state: SimState, rng: Map<Stream, LongArray>? = null): Simulation {
        val context = makeContext(state.spec.seed, state)
        return Simulation(state, listOf(Churn), emptyList(), context.signs, context.resources, rng)
    }

    /** Stands in for the systems: every day it draws from several streams and changes what the draws say. */
    private object Churn : SimSystem {
        override val name = "churn"

        override fun update(state: SimState, ctx: SimContext) {
            val environment = ctx.rng(Stream.ENVIRONMENT)
            state.world.moisture[environment.int(state.world.tiles)] = environment.int(101).toByte()
            val nature = ctx.rng(Stream.NATURE)
            val animals = state.animals
            animals.tile[nature.int(animals.count)] = nature.int(state.world.tiles)
            val behaviour = ctx.rng(Stream.BEHAVIOUR)
            val humans = state.humans
            val slot = behaviour.int(humans.count)
            humans.health[slot] = behaviour.float() * 100
            humans.tile[slot] = behaviour.int(state.world.tiles)
            if (behaviour.chance(0.1f)) {
                ctx.events += SimEvent(state.tick, EventKind.JOURNEY, actor = humans.id[slot], keep = behaviour.chance(0.5f))
            }
        }
    }
}
