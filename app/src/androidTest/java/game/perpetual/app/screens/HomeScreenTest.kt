package game.perpetual.app.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.home.HomeScreen
import game.perpetual.app.screens.home.SavedWorldsScreen
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession()
    private val did = ArrayList<String>()
    private val save = SaveSlot("w-a", SaveHeader("Ireka's World", 411 * 365, 7, 128, 30, "0.1.0", 1, 0))

    private fun home(help: Boolean = true) = compose.setContent {
        HomeScreen(
            session,
            onNewWorld = { did += "new" },
            onOpenWorld = { did += "open $it" },
            onSavedWorlds = { did += "saved" },
            onSettings = { did += "settings" },
            onHelp = if (help) ({ did += "help" }) else null,
        )
    }

    @Test
    fun everyButtonDoesItsThing() {
        session.saved = listOf(save)
        home()
        compose.onNodeWithText(text(R.string.home_continue_world, "Ireka's World", 412)).assertIsDisplayed().performClick()
        for (id in listOf(R.string.home_new_world, R.string.home_saved_worlds, R.string.home_settings, R.string.home_help)) {
            compose.onNode(button(id)).performClick()
        }
        compose.waitForIdle()
        assertEquals(listOf("open w-a", "new", "saved", "settings", "help"), did)
    }

    @Test
    fun withoutASaveThereIsNothingToContinue() {
        home(help = false)
        compose.onNodeWithText(text(R.string.home_continue)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.home_help)).assertDoesNotExist()
    }

    @Test
    fun aDamagedSaveOffersItsBackup() {
        session.saved = listOf(save)
        session.outcome = SaveOutcome.Failed(SaveError.DAMAGED, hasBackup = true)
        home()
        compose.onNodeWithText(text(R.string.home_continue)).performClick()
        compose.onNodeWithText(text(R.string.world_save_error_damaged)).assertIsDisplayed()
        session.outcome = SaveOutcome.Done()
        compose.onNodeWithText(text(R.string.home_open_backup)).performClick()
        compose.waitForIdle()
        assertEquals("load w-a true", session.calls.last())
        assertEquals(listOf("open w-a"), did)
    }

    @Test
    fun whatWasDroppedIsReadBeforeTheWorldOpens() {
        session.saved = listOf(save)
        session.outcome = SaveOutcome.Done(listOf("node x"))
        home()
        compose.onNodeWithText(text(R.string.home_continue)).performClick()
        compose.onNodeWithText(text(R.string.home_dropped, "node x")).assertIsDisplayed()
        assertEquals(emptyList<String>(), did)
        compose.onNodeWithText(text(R.string.home_ok)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("open w-a"), did)
    }

    @Test
    fun aFailedLoadCanBeDismissed() {
        session.saved = listOf(save)
        session.outcome = SaveOutcome.Failed(SaveError.TOO_NEW)
        home()
        compose.onNodeWithText(text(R.string.home_continue)).performClick()
        compose.onNodeWithText(text(R.string.home_ok)).performClick()
        compose.onNodeWithText(text(R.string.world_save_error_too_new)).assertDoesNotExist()
        session.outcome = SaveOutcome.Failed(SaveError.DAMAGED, hasBackup = true)
        compose.onNodeWithText(text(R.string.home_continue)).performClick()
        compose.onNodeWithText(text(R.string.home_cancel)).performClick()
        compose.onNodeWithText(text(R.string.world_save_error_damaged)).assertDoesNotExist()
        assertEquals(emptyList<String>(), did)
    }

    @Test
    fun savedWorldsCanBeOpenedAndLeft() {
        session.saved = listOf(save, SaveSlot("broken", null))
        compose.setContent { SavedWorldsScreen(session, { did += "open $it" }, { did += "back" }) }
        compose.onNodeWithText(text(R.string.home_unreadable_save, "broken")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.home_save_line, "Ireka's World", 412, 30)).performClick()
        compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("open w-a", "back"), did)
    }

    @Test
    fun aWorldCanBeImported() {
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "import.ppw")
        file.writeText("x")
        val picker = FakePicker(Uri.fromFile(file))
        compose.setContent { picker.Around { SavedWorldsScreen(session, { did += "open $it" }, {}) } }
        compose.onNode(button(R.string.home_import)).performClick()
        compose.waitForIdle()
        assertEquals("import", session.calls.first())
        assertEquals(1, did.size)
        file.delete()
    }
}
