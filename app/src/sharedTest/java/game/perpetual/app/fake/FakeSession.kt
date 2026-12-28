package game.perpetual.app.fake

import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.SimSession
import game.perpetual.app.session.Speed
import game.perpetual.app.settings.Settings
import game.perpetual.app.settings.SettingsStore
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicReference

/**
 * A session for testing screens: no thread, no files. It keeps what it was sent, and a test sets what it answers. Nothing changes
 * by itself except the speed.
 */
open class FakeSession(var state: SimState = makeState(), val context: SimContext = makeContext()) : SimSession {
    val sent = ArrayList<Command>()
    val calls = ArrayList<String>()
    var result: CommandResult = CommandResult.Ok()
    var outcome: SaveOutcome = SaveOutcome.Done()
    var saved: List<SaveSlot> = emptyList()
    var canPin = true

    override val latest = AtomicReference<Snapshot?>(null)
    override val inspect = MutableStateFlow<InspectView?>(null)
    override val status = MutableStateFlow(SessionStatus(Speed.PAUSED, Heat.NONE, frameCap = 60))

    override fun start(state: SimState) {
        calls += "start"
        this.state = state
    }

    override fun stop() {
        calls += "stop"
    }

    override fun setSpeed(s: Speed) {
        calls += "setSpeed $s"
        status.update { SessionStatus(s, it.heat, it.frameCap, it.crashedAt, it.saveFailed) }
    }

    override fun setMapMode(mode: MapMode, deposit: Deposit?) {
        calls += "setMapMode $mode $deposit"
    }

    override fun send(c: Command, onResult: (CommandResult) -> Unit) {
        sent += c
        onResult(result)
    }

    override fun select(ref: Ref?) {
        calls += "select $ref"
    }

    override fun pin(human: Int, on: Boolean, onResult: (Boolean) -> Unit) {
        calls += "pin $human $on"
        onResult(canPin)
    }

    override suspend fun <T> query(read: (SimState, SimContext) -> T): T = read(state, context)

    override suspend fun slots(): List<SaveSlot> = saved

    override suspend fun save(slot: String): SaveOutcome = outcome.also { calls += "save $slot" }

    override suspend fun load(slot: String, backup: Boolean): SaveOutcome = outcome.also { calls += "load $slot $backup" }

    override suspend fun export(out: OutputStream): SaveOutcome = outcome.also { calls += "export" }

    override suspend fun import(input: InputStream): SaveOutcome = outcome.also { calls += "import" }
}

/** Settings that last as long as the test. */
class FakeSettings(start: Settings = Settings()) : SettingsStore {
    override val current = MutableStateFlow(start)

    override suspend fun update(change: (Settings) -> Settings) = current.update(change)
}
