package game.perpetual.app.session

import android.os.Handler
import android.os.Looper
import game.perpetual.app.BuildConfig
import game.perpetual.app.settings.Settings
import game.perpetual.app.settings.SettingsStore
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tick
import game.perpetual.core.engine.Simulation
import game.perpetual.core.inspect.describe
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveMeta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** What makes a simulation of a world: `newSimulation` in the app. */
typealias SimulationFactory = (state: SimState, rng: Map<Stream, LongArray>?, log: Log?, strict: Boolean) -> Simulation

/** The section title of an [InspectView] that stands for "Could not read this" (spec 11.2). */
const val UNREADABLE_SECTION = "inspect_error"

/**
 * [SimSession] on one thread of its own (spec 9.4), which alone touches the world. Files are read and written on [io]: the saved
 * worlds one at a time and in the order that they were asked for, the player's own streams and the parsing of a save beside that,
 * so that a slow one holds up no save.
 *
 * [folder] holds the saved worlds and [tree] is what a loaded world is matched against. [main] is where [send] and [pin] answer.
 * [close] it when the owner goes; it saves nothing, so [stop] comes first.
 */
class ThreadedSimSession(
    private val factory: SimulationFactory,
    folder: File,
    private val tree: TechTree,
    private val settings: SettingsStore,
    private val heat: HeatSensor,
    private val clock: Clock = DeviceClock,
    private val log: Log? = null,
    private val strict: Boolean = BuildConfig.DEBUG,
    private val gameVersion: String = BuildConfig.VERSION_NAME,
    private val main: Executor = mainThread(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val driver: SimDriver = SimThread(log),
    private val describer: (SimState, Ref) -> InspectView = ::describe,
) : SimSession,
    AutoCloseable {
    override val latest = AtomicReference<Snapshot?>(null)

    private val inspected = MutableStateFlow<InspectView?>(null)
    override val inspect: StateFlow<InspectView?> = inspected.asStateFlow()

    private val state = MutableStateFlow(SessionStatus(Speed.PAUSED, Heat.NONE, settings.current.value.frameCap))
    override val status: StateFlow<SessionStatus> = state.asStateFlow()

    private val store = SaveStore(folder)
    private val files = io.limitedParallelism(1)
    private val writes = CoroutineScope(SupervisorJob() + files)

    // Everything below belongs to the simulation thread

    private class Running(val state: SimState, val simulation: Simulation)

    private var world: Running? = null
    private var speed = Speed.PAUSED
    private var crashedAt: Tick? = null
    private var saveFailed: SaveOutcome.Failed? = null

    /** True from [stop] until the screen asks for something again: then nothing wakes the thread. */
    private var background = false

    private val rules = HeatRules(heat)
    private var heatReadAt: Long? = null
    private val pacer = Pacer()
    private val meter = RateMeter()
    private var pace = 0f

    /** Running time since the last autosave, and up to when it has been counted. */
    private var ran = 0L
    private var countedTo = 0L

    private val buffers = SnapshotBuffers()
    private var mode = MapMode.NORMAL
    private var deposit: Deposit? = null
    private var redraw = false
    private var drawnAt = 0L

    private var selected: Ref? = null
    private var reread = false
    private var readAt = 0L
    private var unreadable = false

    private var lastSaveSize = 1 shl 16

    init {
        driver.start(::turn)
    }

    /**
     * Opens [state], paused, after an autosave of the open world. If that cannot be written for lack of room or memory, the open
     * world stays and the failure is in [status].
     */
    override fun start(state: SimState) = fromScreen {
        count(clock.nanos())
        speed = Speed.PAUSED
        publish()
        if (keepOpenWorld() != null) return@fromScreen
        try {
            open(build(state, null))
        } catch (e: Throwable) {
            log?.error("the new world could not be started", e)
            world = null
            latest.set(null)
            crashedAt = state.tick
            publish()
        }
    }

    /**
     * Pauses and saves to the slot `auto` (spec 9.6). It returns when the save is on disk, so that the process may end after it.
     * The world stays; [resume] or any call of the screen goes on with it.
     */
    override fun stop() {
        val saved = CountDownLatch(1)
        val posted = driver.post {
            count(clock.nanos())
            speed = Speed.PAUSED
            background = true
            redraw = true
            publish()
            val running = world
            if (running == null || crashedAt != null) {
                saved.countDown()
            } else {
                persist(running, shown = true) { save -> store.write(SaveStore.LEFT) { save.writeTo(it) } }
                    .invokeOnCompletion { saved.countDown() }
            }
        }
        if (posted && !saved.await(STOP_WAIT_SECONDS, TimeUnit.SECONDS)) log?.warn("leaving did not wait for the save to finish")
    }

    /** The screen is back after [stop]. The game stays paused. */
    fun resume() = fromScreen {}

    override fun setSpeed(s: Speed) = fromScreen {
        if (world != null && crashedAt == null) {
            count(clock.nanos())
            speed = s
            publish()
        }
    }

    override fun setMapMode(mode: MapMode, deposit: Deposit?) = fromScreen {
        this.mode = mode
        this.deposit = deposit
        redraw = true
    }

    override fun send(c: Command, onResult: (CommandResult) -> Unit) = fromScreen {
        val running = world
        val result = if (running == null || crashedAt != null) {
            CommandResult.Refused(Refusal.NOTHING_TO_AFFECT)
        } else {
            try {
                running.simulation.apply(c)
            } catch (e: Throwable) {
                // The world may be half changed
                crash(e)
                CommandResult.Refused(Refusal.NOTHING_TO_AFFECT)
            }
        }
        changed()
        main.execute { onResult(result) }
    }

    override fun select(ref: Ref?) = fromScreen {
        selected = ref
        unreadable = false
        inspected.value = null
        if (ref != null) read(clock.nanos())
    }

    override fun pin(human: Int, on: Boolean, onResult: (Boolean) -> Unit) = fromScreen {
        val running = world
        val done = running != null && setPin(running.state, human, on)
        changed()
        main.execute { onResult(done) }
    }

    /** Throws [IllegalStateException] if there is no world, and passes on whatever [read] throws. */
    override suspend fun <T> query(read: (SimState, SimContext) -> T): T = onSim {
        val running = checkNotNull(world) { "there is no world" }
        read(running.state, running.simulation.context)
    }

    override suspend fun slots(): List<SaveSlot> = withContext(files) { store.slots() }

    override suspend fun save(slot: String): SaveOutcome {
        if (!SaveStore.isName(slot) || SaveStore.isReserved(slot)) {
            log?.warn("refused to save to a bad or reserved slot")
            return SaveOutcome.Failed(SaveError.IO)
        }
        return onSim {
            val running = savable()
            if (running == null) {
                CompletableDeferred(unsavable())
            } else {
                persist(running, shown = false) { save -> store.write(slot) { save.writeTo(it) } }
            }
        }.await()
    }

    override suspend fun load(slot: String, backup: Boolean): SaveOutcome {
        if (!SaveStore.isName(slot)) return SaveOutcome.Failed(SaveError.IO)
        resume()
        val result = try {
            val stream = withContext(files) { store.open(slot, backup) }
            // Parsed beside the saves: an open file stays readable when a later save takes its name
            withContext(io) { stream.use { SaveCodec.read(it, tree) } }
        } catch (e: IOException) {
            log?.warn("a save could not be read: ${e.javaClass.simpleName}")
            LoadResult.Failed(SaveError.IO)
        }
        return when (result) {
            is LoadResult.Loaded -> replace(result)

            is LoadResult.Failed -> {
                val offer = !backup && result.reason in BACKUP_HELPS && withContext(files) { store.hasBackup(slot) }
                SaveOutcome.Failed(result.reason, hasBackup = offer)
            }
        }
    }

    override suspend fun export(out: OutputStream): SaveOutcome {
        val (save, failure) = onSim {
            val running = savable()
            if (running == null) {
                null to unsavable()
            } else {
                try {
                    serialise(running) to null
                } catch (e: Throwable) {
                    null to saveFailure(e, null)
                }
            }
        }
        if (save == null) return failure!!
        return withContext(io) {
            try {
                save.writeTo(out)
                out.flush()
                SaveOutcome.Done()
            } catch (e: Exception) {
                // A stream of the file picker can throw more than IOException
                log?.warn("an export could not be written: ${e.javaClass.simpleName}")
                SaveOutcome.Failed(SaveError.IO, save.size().toLong())
            }
        }
    }

    override suspend fun import(input: InputStream): SaveOutcome {
        resume()
        return when (val result = withContext(io) { SaveCodec.read(input, tree) }) {
            is LoadResult.Loaded -> replace(result)
            is LoadResult.Failed -> SaveOutcome.Failed(result.reason)
        }
    }

    /** For `onTrimMemory`: at the background level and above, the spare snapshots go (spec 9.6). */
    fun trimMemory(level: Int) {
        driver.post { if (level >= TRIM_BACKGROUND) buffers.trim(latest.get()) }
    }

    override fun close() {
        driver.post { background = true }
        driver.close()
        heat.close()
    }

    /** Returns when every save that was asked for has been written. */
    internal suspend fun flush() = withContext(files) {}

    // The loop

    /** One turn of the loop: at most one tick. Returns the nanoseconds until there is something to do again. */
    private fun turn(): Long {
        if (background) return Long.MAX_VALUE
        val now = clock.nanos()
        count(now)
        readHeat(now)
        val options = settings.current.value
        setPace(options, now)
        if (pacer.due(now)) {
            pacer.ticked(now)
            step(options)
        }
        autosaveIfDue(options)
        if (redraw && now - drawnAt >= FRAME) draw(now)
        if (reread && now - readAt >= READ_EVERY) read(now)
        publish()
        return sleep(clock.nanos())
    }

    private fun count(now: Long) {
        if (world != null && speed != Speed.PAUSED) ran += now - countedTo
        countedTo = now
    }

    private fun readHeat(now: Long) {
        val last = heatReadAt
        if (last != null && now - last < HEAT_EVERY) return
        heatReadAt = now
        rules.update(now)
    }

    private fun setPace(options: Settings, now: Long) {
        val wanted = when (speed) {
            Speed.PAUSED -> 0f
            Speed.DAY -> 1f
            Speed.WEEK -> 7f
            Speed.MONTH -> 30f
            Speed.MAX -> Float.POSITIVE_INFINITY
        }
        val allowed = minOf(wanted, rules.tickCap(options))
        pacer.setRate(allowed, now)
        if (allowed == pace) return
        pace = allowed
        meter.restart(allowed, now)
        redraw = true
    }

    private fun step(options: Settings) {
        val running = world ?: return
        val chronicle = running.state.chronicle
        // Events of the player's own commands are still waiting. They go into the chronicle first and pause nothing
        val before = chronicle.size + running.state.events.count { it.keep }
        try {
            running.simulation.step()
        } catch (e: Throwable) {
            crash(e)
            return
        }
        meter.tick(clock.nanos())
        for (i in before until chronicle.size) {
            val event = chronicle[i]
            val pause = when (event.kind) {
                EventKind.DISCOVERY -> options.pauseOnDiscovery
                EventKind.DEATH -> event.other >= 0 && options.pauseOnPerpetualDeath
                EventKind.WORLD_EMPTY -> options.pauseOnLastDeath
                else -> false
            }
            if (pause) speed = Speed.PAUSED
        }
        changed()
    }

    private fun sleep(now: Long): Long {
        var wait = minOf(HEAT_EVERY, pacer.wait(now))
        if (redraw && world != null) wait = minOf(wait, drawnAt + FRAME - now)
        if (reread) wait = minOf(wait, readAt + READ_EVERY - now)
        return maxOf(0L, wait)
    }

    /** Spec 11.2: the simulation stops, and from here on nothing of this world is saved. */
    private fun crash(cause: Throwable) {
        val tick = world?.state?.tick ?: 0
        log?.error("the simulation stopped at day $tick", cause)
        crashedAt = tick
        speed = Speed.PAUSED
        publish()
    }

    private fun publish() {
        val frames = rules.frameCap(settings.current.value)
        val old = state.value
        if (old.speed == speed && old.heat == rules.heat && old.frameCap == frames && old.crashedAt == crashedAt &&
            old.saveFailed === saveFailed
        ) {
            return
        }
        state.value = SessionStatus(speed, rules.heat, frames, crashedAt, saveFailed)
    }

    // What the screen sees

    private fun changed() {
        redraw = true
        reread = selected != null && !unreadable
    }

    private fun draw(now: Long) {
        val running = world ?: return
        redraw = false
        drawnAt = now
        val buffer = buffers.next(running.state.spec.side)
        try {
            running.simulation.fill(buffer, mode, deposit)
        } catch (e: Throwable) {
            if (crashedAt == null) crash(e)
            return
        }
        buffer.ticksPerSecond = if (speed == Speed.PAUSED) 0f else meter.rate
        latest.set(buffer)
    }

    private fun read(now: Long) {
        reread = false
        readAt = now
        val ref = selected ?: return
        val running = world ?: return
        val view = try {
            describer(running.state, ref)
        } catch (e: Throwable) {
            log?.warn("could not describe the selected thing: ${e.javaClass.simpleName}")
            unreadable = true
            InspectView(ref, "", listOf(UNREADABLE_SECTION to emptyList()), gone = false)
        }
        inspected.value = keepingFacts(inspected.value, view)
    }

    /** What is gone keeps what was last known of it (spec 10.6). */
    private fun keepingFacts(old: InspectView?, new: InspectView): InspectView = when {
        !new.gone || old == null || old.ref != new.ref -> new
        old.gone -> old
        else -> InspectView(new.ref, old.title, old.sections + new.sections, gone = true)
    }

    // Worlds

    private fun build(state: SimState, rng: Map<Stream, LongArray>?) = Running(state, factory(state, rng, log, strict))

    private fun open(next: Running) {
        val now = clock.nanos()
        world = next
        speed = Speed.PAUSED
        crashedAt = null
        ran = 0
        countedTo = now
        selected = null
        inspected.value = null
        reread = false
        draw(now)
        publish()
    }

    /** Puts a loaded world in the place of the open one, which is autosaved first. Until then the open one is untouched. */
    private suspend fun replace(loaded: LoadResult.Loaded): SaveOutcome = onSim {
        val next = try {
            build(loaded.state, loaded.rng)
        } catch (e: Throwable) {
            log?.error("the loaded world could not be started", e)
            return@onSim SaveOutcome.Failed(SaveError.DAMAGED)
        }
        count(clock.nanos())
        speed = Speed.PAUSED
        publish()
        keepOpenWorld() ?: SaveOutcome.Done(loaded.report).also { open(next) }
    }

    // Saving

    private fun savable(): Running? = world?.takeIf { crashedAt == null }

    private fun unsavable() = SaveOutcome.Failed(if (crashedAt == null) SaveError.IO else SaveError.DAMAGED)

    private fun autosaveIfDue(options: Settings) {
        val every = options.autosaveMinutes * MINUTE
        if (every > 0 && ran >= every) savable()?.let(::autosave)
    }

    private fun autosave(running: Running): Deferred<SaveOutcome> {
        ran = 0
        return persist(running, shown = true) { save -> store.writeAutosave { save.writeTo(it) } }
    }

    /**
     * Autosaves the open world before another takes its place (spec 9.6), and waits here for the disk, so that what the screen
     * asks next comes after. Returns the failure if the open world has to stay.
     */
    private fun keepOpenWorld(): SaveOutcome.Failed? {
        val running = savable() ?: return null
        ran = 0
        var save: ByteArrayOutputStream? = null
        var mayWorkLater = false
        val failed = try {
            val bytes = serialise(running).also { save = it }
            runBlocking(files) { store.writeAutosave { bytes.writeTo(it) } }
            null
        } catch (e: Throwable) {
            mayWorkLater = save != null || e is OutOfMemoryError
            saveFailure(e, save)
        }
        // Posted, so that it comes after the answers of the writes that were on their way
        driver.post { noteSave(failed ?: SaveOutcome.Done(), shown = true) }
        // A world that no save can ever hold would keep every other world out, so it does not stay
        return failed.takeIf { mayWorkLater }
    }

    /** The whole world as the bytes of a save. */
    private fun serialise(running: Running): ByteArrayOutputStream {
        val out = ByteArrayOutputStream(lastSaveSize + lastSaveSize / 8)
        SaveCodec.write(running.state, running.simulation.rngStates(), SaveMeta(clock.millis(), gameVersion), out)
        lastSaveSize = out.size()
        return out
    }

    /**
     * Turns the world into bytes here, on the simulation thread, and gives them to [write] on [files]. [shown] puts a failure into
     * the status, for a save that nobody waits for.
     */
    private fun persist(running: Running, shown: Boolean, write: (ByteArrayOutputStream) -> Unit): Deferred<SaveOutcome> {
        val save = try {
            serialise(running)
        } catch (e: Throwable) {
            val failure = saveFailure(e, null)
            noteSave(failure, shown)
            return CompletableDeferred(failure)
        }
        return writes.async {
            val outcome = try {
                write(save)
                SaveOutcome.Done()
            } catch (e: Exception) {
                saveFailure(e, save)
            }
            driver.post { noteSave(outcome, shown) }
            outcome
        }
    }

    /** Why there is no save: [save] is null if the world could not even be turned into bytes. */
    private fun saveFailure(cause: Throwable, save: ByteArrayOutputStream?): SaveOutcome.Failed {
        if (save == null) {
            log?.error("the world could not be turned into a save", cause)
        } else {
            // The message of a file's fault holds its path, and file names are not logged (spec 11.4)
            log?.warn("a save could not be written: ${cause.javaClass.simpleName}")
        }
        val reason = when {
            cause is OutOfMemoryError -> SaveError.TOO_LARGE
            save != null -> SaveError.IO
            cause is IllegalArgumentException -> SaveError.TOO_LARGE
            else -> SaveError.DAMAGED
        }
        return SaveOutcome.Failed(reason, save?.size()?.toLong() ?: 0)
    }

    private fun noteSave(outcome: SaveOutcome, shown: Boolean) {
        if (outcome is SaveOutcome.Done) saveFailed = null
        if (outcome is SaveOutcome.Failed && shown) saveFailed = outcome
        publish()
    }

    // Threads

    /** For what the screen asks: it also ends the quiet after [stop]. */
    private fun fromScreen(task: () -> Unit) {
        driver.post {
            if (background) {
                background = false
                countedTo = clock.nanos()
            }
            task()
        }
    }

    private suspend fun <T> onSim(body: () -> T): T {
        val answer = CompletableDeferred<T>()
        val posted = driver.post {
            try {
                answer.complete(body())
            } catch (e: Throwable) {
                answer.completeExceptionally(e)
            }
        }
        check(posted) { "the session is closed" }
        return answer.await()
    }

    private companion object {
        const val MINUTE = 60_000_000_000L
        const val HEAT_EVERY = 1_000_000_000L

        /** At most 30 snapshots a second (spec 9.4). */
        const val FRAME = 1_000_000_000L / 30

        /** The inspector follows the running world this often. */
        const val READ_EVERY = 250_000_000L
        const val STOP_WAIT_SECONDS = 5L

        /** `ComponentCallbacks2.TRIM_MEMORY_BACKGROUND`. */
        const val TRIM_BACKGROUND = 40

        val BACKUP_HELPS = setOf(SaveError.DAMAGED, SaveError.NOT_A_SAVE, SaveError.IO)

        fun mainThread(): Executor {
            val handler = Handler(Looper.getMainLooper())
            return Executor { handler.post(it) }
        }
    }
}
