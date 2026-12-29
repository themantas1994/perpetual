package game.perpetual.core.engine

import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.PaintHandler

/**
 * The game's simulation of [state]: the systems of spec 13.2 that are built, in their order, and the handlers of the player's
 * commands. Give [rng] from the save for a loaded world, and null for a new one.
 *
 * This is stage 1. A command that belongs to `NatureHandler` or `GodHandler` (spec 8.1) has nobody to take it and makes
 * [Simulation.apply] throw, so no screen may offer it yet.
 */
fun newSimulation(state: SimState, rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false): Simulation = Simulation(
    state,
    systems = listOf(EnvironmentSystem()),
    handlers = listOf(PaintHandler()),
    signs = NoSigns,
    resources = DistanceResourceIndex(),
    rng = rng,
    log = log,
    strict = strict,
)

/** Until B10 nothing that happens leaves a sign. */
internal object NoSigns : Signs {
    override fun raise(tile: TileIndex, phenomenon: Int) = Unit

    override fun near(tile: TileIndex): Long = 0

    override fun roll(tick: Tick) = Unit
}
