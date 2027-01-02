package game.perpetual.app.screens.newworld

import game.perpetual.app.fake.FakeSession
import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.Speed
import game.perpetual.app.ui.slotFor
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveHeader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewWorldStateTest {
    private class FakeMaker : WorldMaker {
        val previews = ArrayList<WorldSpec>()
        val created = ArrayList<WorldSpec>()
        var gate: CompletableDeferred<Unit>? = null
        var fails = false

        override suspend fun preview(spec: WorldSpec): SimState {
            previews += spec
            return makeState()
        }

        override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState {
            created += spec
            onProgress(0.5f)
            gate?.await()
            check(!fails) { "no" }
            return makeState()
        }
    }

    private val session = FakeSession()
    private val maker = FakeMaker()

    private fun TestScope.state(form: NewWorldForm = NewWorldForm(name = "Home", seed = "48213377")) =
        NewWorldState(session, maker, backgroundScope, form)

    @Test
    fun `the form starts with the defaults of the spec`() {
        val spec = NewWorldForm(name = "Home", seed = "48213377").spec()!!
        assertEquals(WorldSpec(48_213_377, 192, 0.45f, 2f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), 30, 2, false), spec)
    }

    @Test
    fun `a form without a name or a seed cannot be created`() {
        assertFalse(NewWorldForm(name = " ", seed = "1").valid)
        assertFalse(NewWorldForm(name = "a", seed = "").valid)
        assertFalse(NewWorldForm(name = "a", seed = "-").valid)
        assertTrue(NewWorldForm(name = "a", seed = "-5").valid)
    }

    @Test
    fun `no more Perpetuals than people`() {
        assertEquals(1, NewWorldForm(name = "a", seed = "1", founders = 1, perpetuals = 5).spec()!!.perpetualFounders)
    }

    @Test
    fun `the preview is redrawn 300 ms after the last change`() = runTest {
        val state = state()
        state.start()
        advanceTimeBy(299)
        state.change { it.copy(seed = "2") }
        advanceTimeBy(299)
        assertEquals(0, maker.previews.size)
        advanceTimeBy(2)
        assertEquals(listOf(2L), maker.previews.map { it.seed })
        assertNotNull(state.preview)
    }

    @Test
    fun `a change that does not touch the land draws nothing`() = runTest {
        val state = state()
        state.start()
        advanceTimeBy(400)
        state.change { it.copy(name = "Other", founders = 5, air = it.air.copy(oxygen = 2f)) }
        advanceTimeBy(400)
        assertEquals(1, maker.previews.size)
    }

    @Test
    fun `creating shows progress, then starts and saves the world`() = runTest {
        maker.gate = CompletableDeferred()
        val state = state()
        state.create()
        state.create() // a second tap does nothing
        runCurrent()
        assertTrue(state.creating)
        assertEquals(0.5f, state.progress)
        assertEquals(1, maker.created.size)
        maker.gate!!.complete(Unit)
        runCurrent()
        assertEquals("Home", session.state.name)
        val slot = slotFor("Home", session.state.spec.seed)
        assertEquals(listOf("start", "save $slot"), session.calls)
        assertEquals(slot, state.createdSlot)
        assertFalse(state.creating)
    }

    @Test
    fun `giving up leaves the form and the open world, and another one can be made`() = runTest {
        maker.gate = CompletableDeferred()
        val state = state()
        state.create()
        runCurrent()
        assertTrue(state.canCancel)
        state.cancel()
        runCurrent()
        assertEquals(listOf(false, false, false), listOf(state.creating, state.canCancel, state.failed))
        assertEquals(emptyList<String>(), session.calls)
        assertEquals(null, state.createdSlot)
        assertEquals(null, state.preview)
        advanceTimeBy(400)
        assertNotNull(state.preview, "the form is drawn again, also if it was left before its first preview")

        maker.gate = null
        state.create()
        runCurrent()
        assertEquals("start", session.calls.first())
    }

    @Test
    fun `giving up before the preview showed the last change draws it then`() = runTest {
        val state = state()
        state.start()
        advanceTimeBy(301)
        state.change { it.copy(seed = "7") }
        maker.gate = CompletableDeferred()
        state.create()
        runCurrent()
        state.cancel()
        advanceTimeBy(301)
        assertEquals(listOf(48_213_377L, 7L), maker.previews.map { it.seed })

        // And nothing is drawn twice
        state.create()
        runCurrent()
        state.cancel()
        advanceTimeBy(301)
        assertEquals(2, maker.previews.size)
    }

    @Test
    fun `nobody starts on a blank world`() {
        val blank = NewWorldForm(name = "a", seed = "1", blank = true).spec()!!
        assertEquals(0 to 0, blank.founders to blank.perpetualFounders)
    }

    @Test
    fun `once the new world has taken its place it is too late to give up`() = runTest {
        val saving = CompletableDeferred<Unit>()
        val slow = object : FakeSession() {
            override suspend fun save(slot: String): SaveOutcome {
                saving.await()
                return super.save(slot)
            }
        }
        val state = NewWorldState(slow, maker, backgroundScope, NewWorldForm(name = "Home", seed = "1"))
        state.create()
        runCurrent()
        assertEquals(true to false, state.creating to state.canCancel)
        state.cancel()
        saving.complete(Unit)
        runCurrent()
        assertNotNull(state.createdSlot)
    }

    @Test
    fun `a world with a taken name and seed gets another name`() = runTest {
        // The fixture world that the fake maker returns has seed 1
        session.saved = listOf(SaveSlot(slotFor("Home", 1), SaveHeader("Home", 0, 1, 128, 0, "0", 1, 0)))
        val state = state(NewWorldForm(name = "Home", seed = "1"))
        state.create()
        runCurrent()
        assertEquals("Home 2", session.state.name)
        assertEquals(slotFor("Home 2", 1), state.createdSlot)
    }

    @Test
    fun `a failure leaves the form`() = runTest {
        maker.fails = true
        val state = state()
        state.create()
        runCurrent()
        assertTrue(state.failed)
        assertFalse(state.creating)
        assertEquals(emptyList<String>(), session.calls)
    }

    @Test
    fun `when the open world has to stay, the new one is not shown and nothing is saved in its name`() = runTest {
        val why = SaveOutcome.Failed(SaveError.IO, bytesNeeded = 3_000_000)
        val full = object : FakeSession() {
            override fun start(state: SimState) {
                calls += "start"
                status.value = SessionStatus(Speed.PAUSED, Heat.NONE, 60, saveFailed = why)
            }
        }
        val state = NewWorldState(full, maker, backgroundScope, NewWorldForm(name = "Home", seed = "1"))
        state.create()
        runCurrent()
        assertEquals(why, state.refused)
        assertEquals(null, state.createdSlot)
        assertEquals(listOf("start"), full.calls)
        assertFalse(state.creating)
        state.change { it.copy(name = "Away") }
        assertEquals(null, state.refused)
    }

    @Test
    fun `a world that cannot be started counts as one that could not be made`() = runTest {
        val broken = object : FakeSession() {
            override suspend fun <T> query(read: (SimState, SimContext) -> T): T = error("there is no world")
        }
        val state = NewWorldState(broken, maker, backgroundScope, NewWorldForm(name = "Home", seed = "1"))
        state.create()
        runCurrent()
        assertTrue(state.failed)
        assertEquals(null, state.createdSlot)
    }

    @Test
    fun `the deposits are those of the land that is there`() {
        val world = makeState()
        world.world.materials += Material(1, "Copper rock", 0, 5f, 2f, 0f, 0f, 0f, FloatArray(12).also { it[0] = 7f })
        world.world.materials += Material(2, "Tin rock", 0, 7f, 3f, 0f, 0f, 0f, FloatArray(12).also { it[1] = 6f })
        world.world.material[3] = 1
        world.world.material[4] = 2
        world.world.water[4] = 1
        assertEquals(setOf(Deposit.COPPER), depositsIn(world))
    }

    @Test
    fun `the preview shows the land's colour, and water`() {
        val world = makeState()
        world.world.bodies += WaterBody(1, "Sea", WaterKind.SEA, 8f, 0f, 1f, 6f)
        world.world.water[1] = 1
        val colours = previewColours(world)
        assertEquals(256, colours.size)
        assertEquals(0xFF7A5C3A.toInt(), colours[0])
        assertTrue(colours[1] != colours[0])
    }
}
