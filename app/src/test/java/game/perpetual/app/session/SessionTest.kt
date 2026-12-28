package game.perpetual.app.session

import game.perpetual.app.settings.Settings
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Speeds, snapshots, commands, queries, the inspector, pins, heat and pauses. */
class SessionTest {
    @TempDir
    lateinit var dir: File

    private val kit by lazy { Kit(File(dir, "worlds")) }

    /** A save may still be on its way, and JUnit is about to delete the folder. */
    @AfterEach
    fun written() = runBlocking { kit.session.flush() }

    private fun started(state: SimState = makeState(), settings: Settings = Settings()): SimState {
        kit.settings.current.value = settings
        kit.session.start(state)
        return state
    }

    @Test
    fun `before a world there is no snapshot and nothing runs`() = runTest {
        assertNull(kit.session.latest.get())
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertEquals(Heat.NONE, kit.status.heat)
        assertEquals(60, kit.status.frameCap)

        kit.session.setSpeed(Speed.MAX)
        kit.run(100)
        assertEquals(Speed.PAUSED, kit.status.speed)

        val results = ArrayList<CommandResult>()
        kit.session.send(Command.UndoPaint) { results += it }
        assertEquals(listOf<CommandResult>(CommandResult.Refused(Refusal.NOTHING_TO_AFFECT)), results)
        assertThrows(IllegalStateException::class.java) { runBlocking { kit.session.query { s, _ -> s.tick } } }
        assertEquals(SaveOutcome.Failed::class, kit.session.save("one")::class)
    }

    @Test
    fun `a world starts paused and is on the screen at once`() {
        val state = started()

        assertEquals(state.world.side, kit.snapshot.side)
        assertEquals(0, kit.snapshot.tick)
        assertEquals(Speed.PAUSED, kit.status.speed)
        kit.run(5_000)
        assertEquals(0, state.tick)
    }

    @Test
    fun `each speed runs its ticks a second`() {
        for ((speed, ticks) in listOf(Speed.DAY to 10, Speed.WEEK to 70, Speed.MONTH to 300, Speed.MAX to 10_000)) {
            val state = started()
            kit.session.setSpeed(speed)
            assertEquals(speed, kit.status.speed)
            kit.run(10_000)
            assertEquals(ticks, state.tick, "$speed")
        }
    }

    @Test
    fun `it says how long it can sleep`() {
        started()
        kit.session.setSpeed(Speed.DAY)
        kit.turn() // the first tick
        kit.run(40)
        val wait = kit.turn()
        assertTrue(wait in 1..1000 * 1_000_000L, "wait $wait")
        kit.session.setSpeed(Speed.MAX)
        assertEquals(0L, kit.turn())
    }

    @Test
    fun `a snapshot is made at most 30 times a second and the oldest of three is filled`() {
        started()
        kit.session.setSpeed(Speed.MAX)
        val seen = ArrayList<Any>()
        var last: Any? = null
        repeat(1000) {
            kit.run(1)
            val now = kit.snapshot
            if (now !== last) seen += now
            last = now
        }

        assertTrue(seen.size in 25..31, "snapshots: ${seen.size}")
        assertEquals(3, seen.toSet().size)
        for (i in 3 until seen.size) assertSame(seen[i - 3], seen[i])
        assertNotSame(seen[0], seen[1])
    }

    @Test
    fun `the snapshot shows the real rate`() {
        started()
        kit.session.setSpeed(Speed.MONTH)
        kit.run(3_000, step = 100) // a slow phone: a turn only ten times a second
        assertEquals(10f, kit.snapshot.ticksPerSecond, 0.5f)
        kit.session.setSpeed(Speed.PAUSED)
        kit.run(100)
        assertEquals(0f, kit.snapshot.ticksPerSecond)
    }

    @Test
    fun `a change of map mode is drawn`() {
        val state = started()
        val before = kit.snapshot.tileColour.copyOf()

        kit.session.setMapMode(MapMode.MOISTURE)
        kit.run(100)

        assertTrue(!before.contentEquals(kit.snapshot.tileColour))
        assertEquals(0, state.tick)
    }

    @Test
    fun `a command runs at once while paused and its result comes back`() {
        val state = started()
        val results = ArrayList<CommandResult>()

        kit.session.send(Command.SetAir(AirPatch(oxygen = 4f))) { results += it }
        kit.session.send(Command.Paint(IntArray(0), 0)) { results += it }

        assertEquals(listOf(CommandResult.Ok(), CommandResult.Refused(Refusal.EMPTY_SELECTION)), results)
        assertEquals(4f, state.world.air.oxygen)
        assertNull(kit.status.crashedAt)
    }

    @Test
    fun `a query reads the world and its failure does not stop the simulation`() = runTest {
        val state = started()

        assertEquals(16, kit.session.query { s, _ -> s.world.side })
        var thrown: Throwable? = null
        try {
            kit.session.query<Int> { _, _ -> error("cannot read") }
        } catch (e: IllegalStateException) {
            thrown = e
        }
        assertEquals("cannot read", thrown?.message)

        kit.session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        assertEquals(30, state.tick)
    }

    @Test
    fun `the selected thing is described, and again as time goes on, at most 4 times a second`() {
        started()
        kit.session.select(Ref.Tile(3))
        assertEquals("day 0", kit.session.inspect.value?.title)

        kit.session.setSpeed(Speed.MONTH)
        kit.described = 0
        kit.run(2_000)

        assertTrue(kit.described in 6..9, "described ${kit.described} times")
        assertTrue(kit.session.inspect.value!!.title != "day 0")

        kit.session.select(null)
        assertNull(kit.session.inspect.value)
    }

    @Test
    fun `a gone thing keeps its last known facts`() {
        started()
        var gone = false
        kit.describe = { _, ref ->
            if (gone) {
                InspectView(ref, "", listOf(link("chronicle", 1)), true)
            } else {
                InspectView(ref, "Ona", listOf(link("about", 2)), false)
            }
        }
        kit.session.select(Ref.Human(7))
        gone = true
        kit.session.setSpeed(Speed.MONTH)
        kit.run(2_000)

        val view = kit.session.inspect.value!!
        assertTrue(view.gone)
        assertEquals("Ona", view.title)
        assertEquals(listOf("about", "chronicle"), view.sections.map { it.first })
    }

    @Test
    fun `a thing that cannot be described says so and the simulation goes on`() {
        val state = started()
        kit.describe = { _, _ -> throw NotImplementedError("not yet") }

        kit.session.select(Ref.Animal(1))
        kit.session.setSpeed(Speed.MONTH)
        kit.run(2_000)

        val view = kit.session.inspect.value!!
        assertEquals(listOf("inspect_error"), view.sections.map { it.first })
        assertEquals(1, kit.described)
        assertEquals(60, state.tick)
        assertNull(kit.status.crashedAt)
    }

    @Test
    fun `20 pins, the 21st pushes out the oldest dead one`() {
        val state = started(makeState { repeat(22) { makeHuman() } })
        val ids = state.humans.id.copyOf(22)
        val answers = ArrayList<Boolean>()
        fun pin(id: Int, on: Boolean = true) = kit.session.pin(id, on) { answers += it }

        for (i in 0 until 20) pin(ids[i])
        assertTrue(answers.all { it })
        pin(ids[20])
        assertEquals(false, answers.last())
        assertEquals(20, state.pins.size)

        pin(ids[3]) // pinned already
        assertEquals(true, answers.last())
        assertEquals(20, state.pins.size)

        state.humans.remove(state.humans.slotOf(ids[5]))
        state.humans.remove(state.humans.slotOf(ids[2]))
        pin(ids[20])
        assertEquals(true, answers.last())
        assertTrue(ids[2] !in state.pins, "the dead one pinned first goes")
        assertTrue(ids[5] in state.pins)

        pin(ids[20], on = false)
        assertEquals(true, answers.last())
        assertEquals(19, state.pins.size)
        kit.run(100)
        val followed = (0 until kit.snapshot.humanCount).count { kit.snapshot.humanFlags[it].toInt() and 8 != 0 }
        assertEquals(18, followed)
    }

    @Test
    fun `heat caps the speed and the frames`() {
        val state = started()
        kit.session.setSpeed(Speed.MAX)
        kit.heat.status = 2
        kit.run(1_000)
        assertEquals(Heat.MODERATE, kit.status.heat)
        assertEquals(30, kit.status.frameCap)
        assertEquals(Speed.MAX, kit.status.speed)

        var before = state.tick
        kit.run(2_000)
        assertEquals(30, state.tick - before)

        kit.heat.status = 4
        kit.run(1_000)
        before = state.tick
        kit.run(2_000)
        assertEquals(6, state.tick - before)
        assertEquals(Heat.SEVERE, kit.status.heat)
    }

    @Test
    fun `without heat limits only severe heat slows the game`() {
        val state = started(settings = Settings(heatLimits = false))
        kit.session.setSpeed(Speed.MONTH)
        kit.heat.status = 2
        kit.run(1_000)
        var before = state.tick
        kit.run(2_000)
        assertEquals(60, state.tick - before)
        assertEquals(60, kit.status.frameCap)

        kit.heat.status = 3
        kit.run(1_000)
        before = state.tick
        kit.run(2_000)
        assertEquals(6, state.tick - before)
    }

    @Test
    fun `the frame cap follows the settings, also while paused`() {
        started()
        kit.settings.current.value = Settings(frameCap = 30)
        kit.run(1_100)
        assertEquals(30, kit.status.frameCap)
    }

    @Test
    fun `it pauses for the events the player chose`() {
        fun speedAfter(settings: Settings, event: (SimState) -> SimEvent): Speed {
            started(settings = settings)
            kit.session.setSpeed(Speed.MONTH)
            kit.run(100)
            kit.system.raise += event
            kit.run(100)
            return kit.status.speed
        }

        val perpetual = { s: SimState -> SimEvent(s.tick, EventKind.DEATH, actor = 1, other = 9, keep = true) }
        val pinned = { s: SimState -> SimEvent(s.tick, EventKind.DEATH, actor = 1, other = -1, keep = true) }
        val first = { s: SimState -> SimEvent(s.tick, EventKind.DISCOVERY, actor = 1, tag = "speech", keep = true) }
        val again = { s: SimState -> SimEvent(s.tick, EventKind.DISCOVERY, actor = 1, tag = "speech") }
        val empty = { s: SimState -> SimEvent(s.tick, EventKind.WORLD_EMPTY, keep = true) }

        assertEquals(Speed.PAUSED, speedAfter(Settings(), perpetual))
        assertEquals(Speed.MONTH, speedAfter(Settings(pauseOnPerpetualDeath = false), perpetual))
        assertEquals(Speed.MONTH, speedAfter(Settings(), pinned))
        assertEquals(Speed.MONTH, speedAfter(Settings(), first))
        assertEquals(Speed.PAUSED, speedAfter(Settings(pauseOnDiscovery = true), first))
        assertEquals(Speed.MONTH, speedAfter(Settings(pauseOnDiscovery = true), again))
        assertEquals(Speed.PAUSED, speedAfter(Settings(), empty))
        assertEquals(Speed.MONTH, speedAfter(Settings(pauseOnLastDeath = false), empty))
    }

    @Test
    fun `what the player did before a tick does not pause it`() {
        val state = started()
        state.events += SimEvent(0, EventKind.DEATH, actor = 1, other = 9, keep = true) // as `Kill` leaves it
        kit.session.setSpeed(Speed.MONTH)
        kit.run(100)

        assertEquals(Speed.MONTH, kit.status.speed)
        assertEquals(1, state.chronicle.size)
    }

    @Test
    fun `trimming memory drops the spare snapshots and the game goes on`() {
        started()
        kit.session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        val shown = kit.snapshot
        val at = shown.tick

        kit.session.trimMemory(40)
        assertSame(shown, kit.snapshot)
        kit.run(1_000)

        assertNotNull(kit.session.latest.get())
        assertTrue(kit.snapshot.tick > at)
    }

    @Test
    fun `closing lets go of the heat sensor and takes no more work`() = runTest {
        started()
        kit.session.close()

        assertTrue(kit.heat.closed)
        var failed = false
        try {
            kit.session.query { s, _ -> s.tick }
        } catch (e: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }
}
