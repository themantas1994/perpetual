package game.perpetual.core.engine

import game.perpetual.core.behaviour.BehaviourSystem
import game.perpetual.core.behaviour.SettlementSystem
import game.perpetual.core.behaviour.ViolenceSystem
import game.perpetual.core.behaviour.craftModes
import game.perpetual.core.behaviour.lifeModes
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.god.GodHandler
import game.perpetual.core.humans.DiseaseSystem
import game.perpetual.core.humans.LifecycleSystem
import game.perpetual.core.humans.MemorySystem
import game.perpetual.core.humans.placeFounders
import game.perpetual.core.knowledge.DiscoverySystem
import game.perpetual.core.knowledge.PhenomenonSigns
import game.perpetual.core.knowledge.TransferSystem
import game.perpetual.core.nature.NatureHandler
import game.perpetual.core.nature.NatureSystem
import game.perpetual.core.nature.addDefaultSpecies
import game.perpetual.core.nature.seedLife
import game.perpetual.core.perpetual.PerpetualSystem
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.PaintHandler

/**
 * The game's simulation of [state]: [gameSystems], and the handlers of the player's commands, which take every command of spec 8.1.
 * Give [rng] from the save for a loaded world, and null for a new one. A world without species, as those saved in stage 1, gets the
 * default ones.
 */
fun newSimulation(state: SimState, rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false): Simulation =
    simulationWith(emptyList(), state, rng, log, strict)

/** [newSimulation] with [more] systems after those of the game. */
internal fun simulationWith(more: List<SimSystem>, state: SimState, rng: Map<Stream, LongArray>?, log: Log?, strict: Boolean): Simulation {
    if (state.plantSpecies.isEmpty() && state.animalSpecies.isEmpty()) addDefaultSpecies(state)
    val resources = DistanceResourceIndex()
    val simulation = Simulation(
        state,
        systems = gameSystems() + more,
        handlers = listOf(PaintHandler(), NatureHandler(), GodHandler()),
        signs = PhenomenonSigns(state),
        resources = resources,
        rng = rng ?: streamsFrom(state),
        log = log,
        strict = strict,
    )
    if (rng == null) resources.rebuild(state)
    return simulation
}

/** The systems of spec 13.2 in their order, made anew for each world. */
internal fun gameSystems(): List<SimSystem> = listOf(
    EnvironmentSystem(),
    NatureSystem(),
    BehaviourSystem(lifeModes + craftModes),
    SettlementSystem(),
    DiscoverySystem(),
    TransferSystem(),
    ViolenceSystem(),
    DiseaseSystem(),
    LifecycleSystem(),
    PerpetualSystem(),
    MemorySystem(),
)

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
 * Steps 6 and 7 of spec 2.11, on a world fresh from `generateWorld`: gives it life, runs five years of weather and nature, and then
 * places the founders. This takes seconds. [onProgress] gets the share done after each day, and ends the work if it throws. A blank
 * world gets its species, and neither years nor people: nothing lives there yet, and there is nothing to drink.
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
    placeFounders(state, simulation.context)
}
