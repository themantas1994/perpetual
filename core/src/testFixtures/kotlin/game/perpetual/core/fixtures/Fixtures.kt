package game.perpetual.core.fixtures

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.World
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.createRng

/** The default air of spec 2.4. */
val defaultAir = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)

/** A map of Loam (material 0) with default air and no water. */
fun makeWorld(side: Int = 16): World = World(side, latitude = 2f).apply { materials += loam() }

/** A world as [makeWorld] gives it, without life. [patch] changes it: `makeState { world.moisture[3] = 60 }`. */
fun makeState(side: Int = 16, tree: TechTree = fixtureTree, patch: SimState.() -> Unit = {}): SimState {
    val spec = WorldSpec(
        seed = 1,
        side = side,
        seaLevel = 0.45f,
        latitude = 2f,
        richness = 1f,
        air = defaultAir,
        founders = 0,
        perpetualFounders = 0,
        blank = true,
    )
    return SimState(spec, tree).apply {
        world.materials += loam()
        patch()
    }
}

/**
 * Adds a person and returns their id: a woman of 20 in full health on the middle tile, with average genes, no needs and no
 * settlement, who knows nothing. [patch] gets her slot: `s.makeHuman { slot -> health[slot] = 50f }`.
 */
fun SimState.makeHuman(patch: Humans.(slot: Int) -> Unit = {}): Int {
    val id = nextId++
    val slot = humans.add(id)
    with(humans) {
        name[slot] = "Person $id"
        bornTick[slot] = tick - 20 * 365
        tile[slot] = world.tiles / 2 + world.side / 2
        for (i in slot * 8 until slot * 8 + 8) traits[i] = 0.5f
        for (i in slot * 6 until slot * 6 + 6) looks[i] = 0.5f
        maxAgeYears[slot] = 120f
        floatArrayOf(3.5f, 8.5f, 3f, 3f, 3f).copyInto(tolerance, slot * 5)
        health[slot] = 100f
        patch(slot)
    }
    minds[id] = Mind(ArrayList(), ArrayList(), IntArray(0))
    return id
}

/** Random streams from [seed], and fakes for the signs and the resources. Pass the [state] to get its own list of events. */
fun makeContext(seed: Long = 1, state: SimState? = null): FakeContext = FakeContext(seed, state?.events ?: ArrayList())

class FakeContext(seed: Long, override val events: MutableList<SimEvent>) : SimContext {
    override val signs = FakeSigns()
    override val resources = FakeResources()
    private val streams = Stream.entries.map { createRng(seed, it) }

    override fun rng(stream: Stream): Rng = streams[stream.ordinal]
}

/**
 * Remembers what was [raised]. [near] gives the signs of the [current] and the [previous] 30 days, the same everywhere; a test may
 * set both.
 */
class FakeSigns : Signs {
    val raised = ArrayList<Pair<TileIndex, Int>>()
    var current = 0L
    var previous = 0L

    override fun raise(tile: TileIndex, phenomenon: Int) {
        raised += tile to phenomenon
        current = current or (1L shl phenomenon)
    }

    override fun near(tile: TileIndex): Long = current or previous

    override fun roll(tick: Tick) {
        previous = current
        current = 0
    }
}

/** A test sets the [distances], which are the same from every tile. A tag that is not set is nowhere. */
class FakeResources : ResourceIndex {
    val distances = LinkedHashMap<ResourceTag, Int>()

    override fun distance(tag: ResourceTag, tile: TileIndex): Int = distances[tag] ?: 255

    override fun mask(tile: TileIndex, reach: Int): Int = tagMask(*distances.filterValues { it <= reach }.keys.toTypedArray())

    override fun rebuild(state: SimState) = Unit

    override fun rebuildNear(state: SimState, tiles: IntArray) = Unit

    override fun restore(state: SimState) = Unit
}

private fun loam() = Material(0, "Loam", 0xFF7A5C3A.toInt(), 2f, 0f, 7f, 0f, 0f, FloatArray(Deposit.entries.size))
