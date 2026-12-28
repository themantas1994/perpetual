package game.perpetual.app.session

import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.settings.Settings
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.fixtureTree
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

const val SECOND = 1_000_000_000L
const val MINUTE = 60 * SECOND

class FakeClock : Clock {
    var time = 0L

    /** Thrown when a save asks for the time, as if the save ran out of memory. */
    var fault: Throwable? = null
    override fun nanos(): Long = time
    override fun millis(): Long = fault?.let { throw it } ?: (1_798_000_000_000 + time / 1_000_000)
}

class FakeHeat(override var status: Int = 0, var headroom: Float = 0.5f, override var batterySaver: Boolean = false) : HeatSensor {
    var headroomCalls = 0
    var closed = false

    override fun headroom(): Float {
        headroomCalls++
        return headroom
    }

    override fun close() {
        closed = true
    }
}

/**
 * Does the session's work on the thread that asks for it, so that a test decides when a turn comes. Another thread's task never
 * waits for the test's: whoever holds the session runs it, as the queue of the real thread would.
 */
class ManualDriver : SimDriver {
    private var turns: (() -> Long)? = null
    private val test = Thread.currentThread()
    private val queue = ConcurrentLinkedQueue<() -> Unit>()
    private val lock = ReentrantLock()

    @Volatile
    var open = true

    override fun start(turn: () -> Long) {
        turns = turn
    }

    override fun post(task: () -> Unit): Boolean {
        if (!open) return false
        queue.add(task)
        if (Thread.currentThread() == test) lock.withLock(::drain) else drainIfFree()
        return true
    }

    fun turn(): Long {
        val wait = lock.withLock {
            drain()
            turns!!.invoke()
        }
        drainIfFree()
        return wait
    }

    private fun drain() {
        while (true) (queue.poll() ?: return)()
    }

    private fun drainIfFree() {
        while (queue.isNotEmpty() && lock.tryLock()) {
            try {
                drain()
            } finally {
                lock.unlock()
            }
        }
    }

    override fun close() {
        open = false
    }
}

class Lines : Log {
    val all = ArrayList<String>()

    @Synchronized
    override fun error(message: String, cause: Throwable?) {
        all += "ERROR $message ${cause?.message.orEmpty()}"
    }

    @Synchronized
    override fun warn(message: String) {
        all += "WARN $message"
    }

    @Synchronized
    override fun info(message: String) {
        all += "INFO $message"
    }

    @Synchronized
    override fun debug(message: String) {
        all += "DEBUG $message"
    }
}

/** Draws a number a day and writes it into the world, raises what a test asks for, and fails when asked. */
class TestSystem : SimSystem {
    override val name = "test"
    val raise = ArrayList<(SimState) -> SimEvent>()
    var fail = false

    override fun update(state: SimState, ctx: SimContext) {
        if (fail) error("the test system failed")
        val rng = ctx.rng(Stream.ENVIRONMENT)
        state.world.moisture[rng.int(state.world.tiles)] = rng.int(100).toByte()
        for (event in raise) ctx.events += event(state)
        raise.clear()
    }
}

/** Takes `SetAir`, refuses a painting of nothing, and nothing else. */
class TestHandler : CommandHandler {
    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = when (command) {
        is Command.SetAir -> {
            val air = state.world.air
            state.world.air = Air(command.patch.oxygen ?: air.oxygen, air.carbonDioxide, air.poison, air.warmth, air.rain)
            CommandResult.Ok()
        }

        is Command.Paint -> CommandResult.Refused(Refusal.EMPTY_SELECTION)

        else -> null
    }
}

/** A session with a fake clock and heat sensor, driven by hand, whose simulation is made of the test system and handler. */
class Kit(val folder: File, settings: Settings = Settings(), driver: SimDriver? = null, val clock: FakeClock = FakeClock()) {
    val manual = ManualDriver()
    val heat = FakeHeat()
    val settings = FakeSettings(settings)
    val log = Lines()
    val system = TestSystem()

    /** How often the describer ran, and what it gives. */
    var described = 0
    var describe: (SimState, Ref) -> InspectView = { s, ref -> InspectView(ref, "day ${s.tick}", emptyList(), false) }
    var failToBuild = false

    val factory: SimulationFactory = { state, rng, log, strict ->
        check(!failToBuild) { "the simulation cannot be made" }
        Simulation(state, listOf(system), listOf(TestHandler()), FakeSigns(), FakeResources(), rng, log, strict)
    }

    val session = ThreadedSimSession(
        factory = factory,
        folder = folder,
        tree = fixtureTree,
        settings = this.settings,
        heat = heat,
        clock = clock,
        log = log,
        strict = true,
        gameVersion = "0.1.0",
        main = Executor { it.run() },
        driver = driver ?: manual,
        describer = { s, ref ->
            described++
            describe(s, ref)
        },
    )

    /** Lets [millis] pass in steps of [step], with a turn of the loop after each. */
    fun run(millis: Long, step: Long = 1) {
        var left = millis
        while (left > 0) {
            clock.time += minOf(step, left) * 1_000_000
            left -= step
            manual.turn()
        }
    }

    fun turn() = manual.turn()

    val snapshot get() = session.latest.get()!!
    val status get() = session.status.value
}

fun link(label: String, id: Int): Pair<String, List<Row>> = label to listOf(Row.Link(label, Ref.Human(id)))
