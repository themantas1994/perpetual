package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.world.DistanceResourceIndex

/** The shipped tree. */
internal val gameTree: TechTree =
    TreeLoader.load(SimState::class.java.getResourceAsStream("/tech-tree.json")!!.bufferedReader().use { it.readText() })

/** Stands in for `behaviour`: everyone reaches as far, and every purpose presses as much. */
internal class Answers(var reach: Int = 5, var need: Float = 0f) : DiscoveryParts {
    val asked = LinkedHashSet<Purpose>()

    override fun reachOf(s: SimState, slot: Int): Int = reach

    override fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float {
        asked += p
        return need
    }
}

/** The real signs and the real resource index over [state]. */
internal class RealContext(private val state: SimState, seed: Long = 1, base: FakeContext = makeContext(seed, state)) : SimContext by base {
    override val signs: Signs = PhenomenonSigns(state)
    override val resources: ResourceIndex = DistanceResourceIndex().also { it.rebuild(state) }

    /** Looks again at what the map and the stores supply. */
    fun rebuild() = resources.rebuild(state)
}

/** What `doing` holds for a day of this action. */
internal fun SimState.day(action: String): Short = (Instinct.entries.size + tree.action(action).index).toShort()

internal fun SimState.teach(slot: Int, vararg nodes: String) {
    for (id in nodes) {
        val node = tree.node(id).index
        humans.known[slot * 6 + node / 64] = humans.known[slot * 6 + node / 64] or (1L shl (node % 64))
    }
}

internal fun SimState.knows(slot: Int, node: String): Boolean = knowsNode(humans, slot, tree.node(node).index)

internal fun SimState.did(slot: Int, action: String, days: Int) {
    humans.did[slot * (Instinct.entries.size + tree.actions.size) + day(action)] = days.toShort()
}

internal fun List<SimEvent>.of(kind: EventKind): List<SimEvent> = filter { it.kind == kind }

/** Runs the check of the person in slot 0 [times] times, 30 days apart. */
internal fun SimState.check(system: DiscoverySystem, ctx: SimContext, times: Int = 1, each: () -> Unit = {}) {
    tick += (30 - tick % 30) % 30
    repeat(times) {
        system.update(this, ctx)
        each()
        tick += 30
    }
}
