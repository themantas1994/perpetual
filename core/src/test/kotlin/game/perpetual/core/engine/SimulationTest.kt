package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/** A system that does what the test says. */
private class Does(override val name: String = "test", val what: (SimState, SimContext) -> Unit) : SimSystem {
    override fun update(state: SimState, ctx: SimContext) = what(state, ctx)
}

private fun simulation(
    state: SimState,
    vararg systems: SimSystem,
    handlers: List<CommandHandler> = emptyList(),
    signs: Signs = FakeSigns(),
    resources: ResourceIndex = FakeResources(),
    rng: Map<Stream, LongArray>? = null,
) = Simulation(state, systems.toList(), handlers, signs, resources, rng, strict = true)

private fun Simulation.run(ticks: Int) = repeat(ticks) { step() }

/** Takes `SetAir` for the oxygen and `Kill`, for which it only raises the event. */
private class TestHandler : CommandHandler {
    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = when (command) {
        is Command.SetAir -> {
            val air = state.world.air
            state.world.air = Air(command.patch.oxygen ?: air.oxygen, air.carbonDioxide, air.poison, air.warmth, air.rain)
            CommandResult.Ok()
        }

        is Command.Kill -> {
            ctx.events += SimEvent(state.tick, EventKind.DEATH, actor = command.id, tag = DeathCause.GOD.name, keep = true)
            CommandResult.Ok(command.id)
        }

        else -> null
    }
}

/** Draws from two streams and changes the world by what comes out, so that a wrong stream shows in the hash. */
private val gambler = Does("gambler") { s, ctx ->
    s.world.fatigue[ctx.rng(Stream.ENVIRONMENT).int(s.world.tiles)] = ctx.rng(Stream.ENVIRONMENT).int(101).toByte()
    s.world.mined[ctx.rng(Stream.NATURE).int(s.world.tiles)] = ctx.rng(Stream.NATURE).int(101).toByte()
}

class SimulationTest {
    @Test
    fun `a tick runs the systems in their order and counts one day`() {
        val state = makeState()
        val ran = ArrayList<String>()
        val sim = simulation(state, Does { s, _ -> ran += "first ${s.tick}" }, Does { s, _ -> ran += "second ${s.tick}" })

        sim.run(2)

        assertEquals(listOf("first 0", "second 0", "first 1", "second 1"), ran)
        assertEquals(2, state.tick)
    }

    @Test
    fun `the signs roll every 30 ticks, before the systems`() {
        val order = ArrayList<String>()
        val signs = object : Signs by FakeSigns() {
            override fun roll(tick: Tick) {
                order += "roll $tick"
            }
        }
        val sim = simulation(makeState(), Does { s, _ -> if (s.tick % 30 == 0) order += "system ${s.tick}" }, signs = signs)

        sim.run(61)

        assertEquals(listOf("roll 0", "system 0", "roll 30", "system 30", "roll 60", "system 60"), order)
    }

    @Test
    fun `a new world rebuilds the resources and a loaded one restores them`() {
        val calls = ArrayList<String>()
        val resources = object : ResourceIndex by FakeResources() {
            override fun rebuild(state: SimState) {
                calls += "rebuild"
            }

            override fun restore(state: SimState) {
                calls += "restore"
            }
        }

        simulation(makeState(), resources = resources)
        simulation(makeState(), resources = resources, rng = emptyMap())

        assertEquals(listOf("rebuild", "restore"), calls)
    }

    @Test
    fun `the context holds the state's events and the given signs and resources`() {
        val state = makeState()
        val signs = FakeSigns()
        val resources = FakeResources().apply { distances[ResourceTag.WOOD] = 3 }
        val context = simulation(state, signs = signs, resources = resources).context

        assertSame(state.events, context.events)
        assertSame(signs, context.signs)
        assertEquals(3, context.resources.distance(ResourceTag.WOOD, 0))
    }

    @Test
    fun `each stream starts from the seed unless its state is given`() {
        val state = makeState()
        val fresh = simulation(state)
        for (stream in Stream.entries) {
            assertEquals(createRng(state.spec.seed, stream).nextLong(), fresh.context.rng(stream).nextLong(), stream.name)
        }

        val given = longArrayOf(1, 2, 3, 4)
        val loaded = simulation(state, rng = mapOf(Stream.GOD to given))
        assertArrayEquals(given, loaded.rngStates().getValue(Stream.GOD))
        assertArrayEquals(createRng(state.spec.seed, Stream.NATURE).state, loaded.rngStates().getValue(Stream.NATURE))
    }

    @Test
    fun `the states of all streams are given out as copies`() {
        val sim = simulation(makeState())
        val states = sim.rngStates()
        assertEquals(Stream.entries, states.keys.toList())

        states.getValue(Stream.GOD)[0] += 1
        sim.context.rng(Stream.NATURE).nextLong()

        assertArrayEquals(createRng(1, Stream.GOD).state, sim.rngStates().getValue(Stream.GOD))
        assertArrayEquals(createRng(1, Stream.NATURE).state, states.getValue(Stream.NATURE))
    }

    @Test
    fun `a command goes to the handler that takes it, without a tick`() {
        val state = makeState()
        val deaf = object : CommandHandler {
            override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = null
        }
        val sim = simulation(state, handlers = listOf(deaf, TestHandler()))

        assertEquals(CommandResult.Ok(7), sim.apply(Command.Kill(7)))
        assertEquals(0, state.tick)
        assertEquals(1, state.events.size)
        assertThrows(IllegalStateException::class.java) { sim.apply(Command.UndoPaint) }
    }

    @Test
    fun `at the end of a tick kept events go to the chronicle and the list is emptied`() {
        val state = makeState()
        val sim = simulation(
            state,
            Does { s, ctx ->
                ctx.events += SimEvent(s.tick, EventKind.PARTNERED, actor = 1)
                ctx.events += SimEvent(s.tick, EventKind.WORLD_EMPTY, keep = true)
            },
            handlers = listOf(TestHandler()),
        )
        // Raised while the game is paused: it is handled with the next tick
        sim.apply(Command.Kill(7))

        sim.step()

        assertEquals(listOf(EventKind.DEATH, EventKind.WORLD_EMPTY), state.chronicle.map { it.kind })
        assertEquals(emptyList<SimEvent>(), state.events)
        assertEquals(1, state.years.single().deaths[DeathCause.GOD.ordinal])
    }

    @Test
    fun `births and deaths are counted in the year of their tick`() {
        val state = makeState()
        val sim = simulation(
            state,
            Does { s, ctx ->
                if (s.tick == 0 || s.tick == 364) ctx.events += SimEvent(s.tick, EventKind.BIRTH)
                if (s.tick == 365) {
                    ctx.events += SimEvent(s.tick, EventKind.DEATH, tag = DeathCause.COLD.name)
                    ctx.events += SimEvent(s.tick, EventKind.DEATH, tag = DeathCause.AGE.name)
                    ctx.events += SimEvent(s.tick, EventKind.DEATH, tag = DeathCause.AGE.name)
                }
            },
        )

        sim.run(365)
        assertEquals(1, state.years.size)
        assertEquals(2, state.years[0].births)

        sim.run(1)
        assertEquals(2, state.years.size)
        assertEquals(0, state.years[1].births)
        assertEquals(1, state.years[1].deaths[DeathCause.COLD.ordinal])
        assertEquals(2, state.years[1].deaths[DeathCause.AGE.ordinal])
        assertEquals(3, state.years[1].deaths.sum())
        assertEquals(0, state.years[0].deaths.sum())
        assertEquals(emptyList<SimEvent>(), state.chronicle)
    }

    @Test
    fun `a year without births or deaths has its place too`() {
        val state = makeState { tick = 3 * 365 + 5 }

        simulation(state).step()

        assertEquals(4, state.years.size)
    }

    private fun gate(seed: Long, rng: Map<Stream, LongArray>? = null, state: SimState = SpeedGate.state(32, 200, seed)): Simulation {
        val resources = FakeResources().apply { distances[ResourceTag.FRESH_WATER] = 2 }
        return simulation(state, gambler, StandInPeople(), handlers = listOf(TestHandler()), resources = resources, rng = rng)
    }

    private fun Simulation.playWithCommands(from: Int, to: Int) {
        for (tick in from until to) {
            if (tick == 100) apply(Command.SetAir(game.perpetual.core.contracts.AirPatch(oxygen = 4f)))
            if (tick == 1500) apply(Command.Kill(5))
            step()
        }
    }

    /** T-ENG-1 (spec 12.2). */
    @Test
    fun `the same seed and commands give the same state after 2,000 ticks`() {
        fun play(seed: Long): Pair<SimState, Simulation> {
            val state = SpeedGate.state(32, 200, seed)
            val sim = gate(seed, state = state)
            sim.playWithCommands(0, 2_000)
            return state to sim
        }

        val (first, firstSim) = play(1)
        val (again, againSim) = play(1)
        val (other, _) = play(2)

        assertEquals(2_000, first.tick)
        assertEquals(stateHash(first), stateHash(again))
        for (stream in Stream.entries) {
            assertArrayEquals(firstSim.rngStates().getValue(stream), againSim.rngStates().getValue(stream), stream.name)
        }
        assertNotEquals(stateHash(first), stateHash(other))
    }

    /** The part of T-ENG-2 that is the engine's: the save format belongs to A2. */
    @Test
    fun `a new simulation with the saved random states goes on as the old one would have`() {
        val whole = SpeedGate.state(32, 200, 1)
        gate(1, state = whole).playWithCommands(0, 1_000)

        val halves = SpeedGate.state(32, 200, 1)
        val before = gate(1, state = halves)
        before.playWithCommands(0, 500)
        gate(1, rng = before.rngStates(), state = halves).playWithCommands(500, 1_000)

        assertEquals(stateHash(whole), stateHash(halves))
    }
}
