package game.perpetual.app.session

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Tick
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveHeader
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicReference

/** 0, 1, 7 and 30 ticks a second, and unlimited. */
enum class Speed { PAUSED, DAY, WEEK, MONTH, MAX }

enum class Heat { NONE, LIGHT, MODERATE, SEVERE }

class SessionStatus(
    val speed: Speed,
    val heat: Heat,
    val frameCap: Int,
    val crashedAt: Tick? = null,
    val saveFailed: SaveOutcome.Failed? = null,
)

sealed interface SaveOutcome {
    /** After loading, [report] lists what was dropped (spec 9.7). */
    class Done(val report: List<String> = emptyList()) : SaveOutcome

    class Failed(val reason: SaveError, val bytesNeeded: Long = 0, val hasBackup: Boolean = false) : SaveOutcome
}

/**
 * A saved world. [slot] is a file name of `a` to `z`, `0` to `9` and `-`, chosen by the screens; `auto` and `auto-1` to `auto-3`
 * are reserved. [header] is null if it cannot be read.
 */
class SaveSlot(val slot: String, val header: SaveHeader?)

/** The running world, as the screens see it. */
interface SimSession {
    /** Null when there is no world. Use it for one frame and never keep it: the oldest of the three is filled again. */
    val latest: AtomicReference<Snapshot?>
    val inspect: StateFlow<InspectView?>
    val status: StateFlow<SessionStatus>

    fun start(state: SimState)

    fun stop()

    fun setSpeed(s: Speed)

    fun setMapMode(mode: MapMode, deposit: Deposit? = null)

    /** [onResult] runs on the main thread. */
    fun send(c: Command, onResult: (CommandResult) -> Unit)

    fun select(ref: Ref?)

    /** [onResult] gets false if 20 living people are pinned already. */
    fun pin(human: Int, on: Boolean, onResult: (Boolean) -> Unit)

    /** Runs [read] on the simulation thread. It copies out what it needs, changes nothing and draws no random numbers. */
    suspend fun <T> query(read: (SimState, SimContext) -> T): T

    /** The newest first. */
    suspend fun slots(): List<SaveSlot>

    suspend fun save(slot: String): SaveOutcome

    suspend fun load(slot: String, backup: Boolean = false): SaveOutcome

    suspend fun export(out: OutputStream): SaveOutcome

    suspend fun import(input: InputStream): SaveOutcome
}
