package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman

/** A generator that says yes where [yes] does, and keeps every chance it was asked about. [int] always gives 0. */
internal class ScriptRng(var yes: (Float) -> Boolean = { false }) : Rng {
    val asked = ArrayList<Float>()

    override var state: LongArray = LongArray(4)

    override fun nextLong(): Long = 0

    override fun float(): Float = 0f

    override fun int(n: Int): Int = 0

    override fun chance(p: Float): Boolean {
        asked += p
        return yes(p)
    }

    override fun normal(mean: Float, sd: Float): Float = mean
}

internal class ScriptContext(s: SimState, val rng: Rng, private val base: FakeContext = makeContext(state = s)) : SimContext {
    override val signs get() = base.signs
    override val resources get() = base.resources
    override val events get() = base.events

    override fun rng(stream: Stream): Rng = rng
}

/** Bonds and arms in place of the packages of B8 and B2. */
internal class FakeParts : ViolenceParts {
    var bond = 0f
    val changes = ArrayList<Triple<Int, Int, Float>>()
    var arms = 0f
    val armsAsked = ArrayList<Int>()

    override fun bondBetween(s: SimState, a: Int, b: Int): Float = bond

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) {
        changes += Triple(a, b, by)
    }

    override fun armsEffect(s: SimState, slot: Int, ctx: SimContext): Float {
        armsAsked += slot
        return arms
    }
}

/** The fixture tree and `plough` (FARM), `throw` (ARM) given by sharp stone. */
internal val violenceTree: TechTree = TechTree(
    fixtureTree.nodes,
    fixtureTree.actions + ActionDef(6, "plough", Purpose.FOOD, Mode.FARM, tier = 1, givenBy = 0) +
        ActionDef(7, "throw", Purpose.SAFETY, Mode.ARM, tier = 0, givenBy = 2),
    fixtureTree.phenomena,
    2,
)

internal fun SimState.addTown(id: Int = 900, home: Int = world.tiles / 2 + world.side / 2): Settlement {
    val town = Settlement(id, "Town $id", home, 1, -1, 0, 0, FloatArray(22), false, 0f, 0f)
    settlements += town
    return town
}

/** [count] adults who live in [town] and stand on its home tile. Returns their slots. */
internal fun SimState.addMembers(town: Settlement, count: Int): List<Int> = List(count) {
    humans.slotOf(
        makeHuman { slot ->
            settlement[slot] = town.id
            tile[slot] = town.home
        },
    )
}

internal fun SimState.trait(slot: Int, index: Int, value: Float) {
    humans.traits[slot * 8 + index] = value
}

internal fun SimState.injuries(): List<SimEvent> = events.filter { it.kind == EventKind.INJURY }
