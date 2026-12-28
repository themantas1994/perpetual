package game.perpetual.app.screens.home

import game.perpetual.app.fake.FakeSession
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.ui.slotFor
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveHeader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class WorldLoaderTest {
    private fun header(name: String) = SaveHeader(name, 400, 7, 128, 3, "0.1.0", 1, 5)

    private val session = FakeSession()
    private val opened = ArrayList<String>()
    private val loader = WorldLoader(session, TestScope(UnconfinedTestDispatcher())) { opened += it }

    @Test
    fun `continue is the newest save that can be read`() {
        val saves = listOf(SaveSlot("bad", null), SaveSlot("new", header("A")), SaveSlot("old", header("B")))
        assertEquals("new", continueSlot(saves)?.slot)
        assertNull(continueSlot(listOf(SaveSlot("bad", null))))
    }

    @Test
    fun `a loaded world opens in its slot`() {
        session.saved = listOf(SaveSlot("w-a", header("A")))
        loader.load(session.saved[0])
        assertEquals(listOf("load w-a false"), session.calls)
        assertEquals(listOf("w-a"), opened)
    }

    @Test
    fun `an autosave opens in the world's own slot`() {
        session.saved = listOf(SaveSlot("auto", header("A")))
        loader.load(session.saved[0])
        assertEquals(listOf(slotFor("A", 7)), opened)
    }

    @Test
    fun `what was dropped is shown before the world opens`() {
        session.outcome = SaveOutcome.Done(listOf("node x"))
        loader.load(SaveSlot("w-a", header("A")))
        assertEquals(emptyList<String>(), opened)
        assertEquals(listOf("node x"), (loader.problem as LoadProblem.Dropped).lines)
        loader.accept()
        assertEquals(listOf("w-a"), opened)
        assertNull(loader.problem)
    }

    @Test
    fun `a damaged save offers its backup`() {
        session.outcome = SaveOutcome.Failed(SaveError.DAMAGED, hasBackup = true)
        loader.load(SaveSlot("w-a", header("A")))
        val failed = loader.problem as LoadProblem.Failed
        assertEquals(SaveError.DAMAGED, failed.reason)
        session.outcome = SaveOutcome.Done()
        loader.loadBackup()
        assertEquals("load w-a true", session.calls.last())
        assertEquals(listOf("w-a"), opened)
    }

    @Test
    fun `an imported world is saved to a free slot and opened`() {
        session.state.name = "A"
        session.saved = listOf(SaveSlot(slotFor("A", session.state.spec.seed), header("A")))
        loader.import { ByteArrayInputStream(ByteArray(0)) }
        val free = slotFor("A", session.state.spec.seed) + "-2"
        assertEquals(listOf("import", "save $free"), session.calls)
        assertEquals(listOf(free), opened)
    }

    @Test
    fun `a file that cannot be opened is reported`() {
        loader.import { null }
        assertEquals(SaveError.IO, (loader.problem as LoadProblem.Failed).reason)
        assertEquals(emptyList<String>(), session.calls)
    }
}
