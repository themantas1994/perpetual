package game.perpetual.core.engine

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Stream

class Simulation(
    state: SimState,
    systems: List<SimSystem>,
    handlers: List<CommandHandler>,
    signs: Signs,
    resources: ResourceIndex,
    rng: Map<Stream, LongArray>? = null,
    log: Log? = null,
    strict: Boolean = false,
) {
    val context: SimContext get() = TODO("A1")

    fun step(): Unit = TODO("A1")

    fun apply(c: Command): CommandResult = TODO("A1")

    fun fill(s: Snapshot, mode: MapMode = MapMode.NORMAL, deposit: Deposit? = null): Unit = TODO("A1")

    fun rngStates(): Map<Stream, LongArray> = TODO("A1")
}
