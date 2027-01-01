package game.perpetual.core.engine

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.nature.NatureHandler
import game.perpetual.core.nature.NatureSystem
import game.perpetual.core.nature.addDefaultSpecies
import game.perpetual.core.nature.seedLife
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.PaintHandler

/**
 * The game's simulation of [state]: the systems of spec 13.2 that are built, in their order, and the handlers of the player's
 * commands. Give [rng] from the save for a loaded world, and null for a new one. A world without species, as those saved in stage 1,
 * gets the default ones.
 *
 * This is stage 2. A command that belongs to `GodHandler` (spec 8.1) has nobody to take it and makes [Simulation.apply] throw, so
 * no screen may offer it yet.
 */
fun newSimulation(state: SimState, rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false): Simulation {
    if (state.plantSpecies.isEmpty() && state.animalSpecies.isEmpty()) addDefaultSpecies(state)
    val resources = DistanceResourceIndex()
    val simulation = Simulation(
        state,
        systems = listOf(EnvironmentSystem(), NatureSystem()),
        handlers = listOf(PaintHandler(), NatureHandler()),
        signs = NoSigns,
        resources = resources,
        rng = rng ?: streamsFrom(state),
        log = log,
        strict = strict,
    )
    if (rng == null) resources.rebuild(state)
    return simulation
}

/**
 * The streams of a world that comes without them. On day 0 they are those of the seed. A world that has lived already, as after
 * [growLife], gets others, because it drew the first ones on its first days.
 */
private fun streamsFrom(state: SimState): Map<Stream, LongArray> =
    Stream.entries.associateWith { createRng(state.spec.seed + state.tick * DAY_MIX, it).state }

/** Any large odd number: the seeds of neighbouring worlds and days have to stay apart. */
private const val DAY_MIX = 0x2545F4914F6CDD1DL

private const val YEARS_OF_NATURE = 5

/**
 * Step 6 of spec 2.11, on a world fresh from `generateWorld`: gives it life and runs five years of weather and nature. This takes
 * seconds. [onProgress] gets the share done after each day, and ends the work if it throws. A blank world gets its species, and no
 * years: nothing lives there yet.
 */
fun growLife(state: SimState, log: Log? = null, strict: Boolean = false, onProgress: (Float) -> Unit = {}) {
    seedLife(state, createRng(state.spec.seed, Stream.NATURE))
    if (state.spec.blank) return
    val simulation = newSimulation(state, log = log, strict = strict)
    val days = YEARS_OF_NATURE * Limits.DAYS_PER_YEAR
    for (day in 1..days) {
        simulation.step()
        onProgress(day / days.toFloat())
    }
}

/** Until J3 joins `PhenomenonSigns` nothing that happens leaves a sign: there is nobody to see it. */
internal object NoSigns : Signs {
    override fun raise(tile: TileIndex, phenomenon: Int) = Unit

    override fun near(tile: TileIndex): Long = 0

    override fun roll(tick: Tick) = Unit
}
