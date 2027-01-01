package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf

/** Knowledge as the commands need it, without what B11 builds: one node at a time, and a note of each call. */
internal class FakeKnowledge : GodParts {
    val calls = ArrayList<String>()

    override fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray {
        calls += "grant $human $node"
        val at = s.humans.slotOf(human) * 6 + node / 64
        s.humans.known[at] = s.humans.known[at] or (1L shl node)
        return intArrayOf(node)
    }

    override fun forget(s: SimState, human: Int, node: Int): IntArray {
        calls += "forget $human $node"
        val at = s.humans.slotOf(human) * 6 + node / 64
        s.humans.known[at] = s.humans.known[at] and (1L shl node).inv()
        return intArrayOf(node)
    }
}

/** A dry world of Loam with the handler and everything a command needs. */
internal class God(tree: TechTree = fixtureTree, side: Int = 64, seed: Long = 1) {
    val s: SimState = makeState(side, tree)
    val ctx: FakeContext = makeContext(seed, s)
    val knowledge = FakeKnowledge()
    val handler = GodHandler(knowledge)

    fun run(c: Command): CommandResult = checkNotNull(handler.handle(s, c, ctx)) { "not taken" }

    fun ok(c: Command): CommandResult.Ok = assertInstanceOf(CommandResult.Ok::class.java, run(c))

    /** The command is refused for [reason], and nothing at all is changed: no value, no event, no random number. */
    fun refused(reason: Refusal, c: Command) {
        val hash = stateHash(s)
        val events = s.events.size
        val rng = Stream.entries.map { ctx.rng(it).state }
        assertEquals(CommandResult.Refused(reason), run(c))
        assertEquals(hash, stateHash(s), "the state is as it was")
        assertEquals(events, s.events.size)
        Stream.entries.forEachIndexed { i, stream -> assertArrayEquals(rng[i], ctx.rng(stream).state, stream.name) }
    }

    fun tile(x: Int, y: Int): TileIndex = y * s.world.side + x

    /** A lake over these tiles. */
    fun water(vararg tiles: TileIndex) {
        if (s.world.bodies.isEmpty()) s.world.bodies += WaterBody(1, "Lake", WaterKind.LAKE, 0f, 0f, 1f, 6f)
        for (t in tiles) s.world.water[t] = 1
    }

    fun town(home: TileIndex = tile(5, 5)): Settlement {
        val town = Settlement(s.nextId++, "Oba", home, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 10f)
        s.settlements += town
        return town
    }

    fun events(kind: EventKind): List<SimEvent> = s.events.filter { it.kind == kind }
}
