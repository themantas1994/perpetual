package game.perpetual.core.humans

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.Stream
import game.perpetual.core.fixtures.FakeContext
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

/** A context of [s] whose every stream is [rng]. */
internal class ScriptContext(s: SimState, val rng: Rng, private val base: FakeContext = makeContext(state = s)) : SimContext {
    override val signs get() = base.signs
    override val resources get() = base.resources
    override val events get() = base.events

    override fun rng(stream: Stream): Rng = rng
}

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

/** Puts a strain with these values in [slot]. */
internal fun SimState.addStrain(
    slot: Int = 0,
    route: Route = Route.CONTACT,
    spread: Float = 0.4f,
    lethality: Float = 0.001f,
    days: Int = 10,
    immunityDays: Int = 1_000,
): Strain = Strain(slot, "Strain $slot", route, spread, lethality, days, immunityDays, tick).also { strains[slot] = it }

internal fun SimState.sick(): Int = (0 until humans.count).count { humans.infection[it] >= 0 }
