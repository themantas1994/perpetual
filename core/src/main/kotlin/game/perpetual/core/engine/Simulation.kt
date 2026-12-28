package game.perpetual.core.engine

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.YearCount

/**
 * Runs one world (spec 13.2). A tick is the [systems] in the order given, then the events, then one day more. Not thread safe: one
 * thread owns it and its state.
 *
 * With [rng] the world goes on from a save: the streams start from those states and [resources] takes its distances from the state.
 * Without it the streams start from the seed and the distances are worked out anew. When [strict], a value out of range stops the
 * run; otherwise it is brought into range and written to [log] (spec 11.2).
 */
class Simulation(
    private val state: SimState,
    private val systems: List<SimSystem>,
    private val handlers: List<CommandHandler>,
    signs: Signs,
    resources: ResourceIndex,
    rng: Map<Stream, LongArray>? = null,
    log: Log? = null,
    strict: Boolean = false,
) {
    private val streams: List<Rng> = Stream.entries.map { stream ->
        createRng(state.spec.seed, stream).also { made -> rng?.get(stream)?.let { made.state = it } }
    }

    val context: SimContext = Context(signs, resources, state.events, streams)

    private val check = StateCheck(strict, log)
    private val painter = SnapshotPainter(state)

    init {
        if (rng == null) resources.rebuild(state) else resources.restore(state)
    }

    fun step() {
        if (state.tick % PERIOD == 0) context.signs.roll(state.tick)
        for (system in systems) system.update(state, context)
        if (state.tick % PERIOD == 0) check.run(state)
        closeEvents()
        state.tick++
    }

    /** Carries out [c] at once. Its events are dealt with at the end of the next tick. */
    fun apply(c: Command): CommandResult {
        for (handler in handlers) handler.handle(state, c, context)?.let { return it }
        error("no handler takes ${c.javaClass.simpleName}")
    }

    /** Draws the state into [s] and changes nothing. [Snapshot.ticksPerSecond] is for whoever has a clock. */
    fun fill(s: Snapshot, mode: MapMode = MapMode.NORMAL, deposit: Deposit? = null): Unit = painter.fill(s, mode, deposit)

    fun rngStates(): Map<Stream, LongArray> = Stream.entries.associateWith { streams[it.ordinal].state }

    private fun closeEvents() {
        yearOf(state.tick)
        val events = state.events
        for (i in events.indices) {
            val event = events[i]
            if (event.keep) state.chronicle += event
            when (event.kind) {
                EventKind.BIRTH -> yearOf(event.tick).births++
                EventKind.DEATH -> countDeath(event)
                else -> Unit
            }
        }
        events.clear()
    }

    private fun countDeath(event: SimEvent) {
        for (cause in DeathCause.entries) {
            if (cause.name == event.tag) {
                yearOf(event.tick).deaths[cause.ordinal]++
                return
            }
        }
    }

    private fun yearOf(tick: Int): YearCount {
        val year = tick / Limits.DAYS_PER_YEAR
        while (state.years.size <= year) state.years += YearCount()
        return state.years[year]
    }

    private class Context(
        override val signs: Signs,
        override val resources: ResourceIndex,
        override val events: MutableList<SimEvent>,
        private val streams: List<Rng>,
    ) : SimContext {
        override fun rng(stream: Stream): Rng = streams[stream.ordinal]
    }

    private companion object {
        /** The signs turn over and the state is checked every so many ticks. */
        const val PERIOD = 30
    }
}
