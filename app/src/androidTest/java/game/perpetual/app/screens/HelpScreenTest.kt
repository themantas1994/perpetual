package game.perpetual.app.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.screens.help.HelpScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class HelpScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tap(id: Int) {
        compose.onNode(button(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun itTellsOfTheHuntersAndStartsTheTour() {
        var started = false
        compose.setContent { HelpScreen({}, { started = true }, null) }
        compose.onNodeWithText(text(R.string.help_life)).performScrollTo()
        tap(R.string.help_tour)
        assertEquals(true, started)
        compose.onNodeWithText(text(R.string.help_report)).assertDoesNotExist()
    }

    @Test
    fun theErrorReportIsWrittenWhereThePlayerPicks() {
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "report.txt")
        val picker = FakePicker(Uri.fromFile(file))
        compose.setContent { picker.Around { HelpScreen({}, null, { it.write("the report".toByteArray()) }) } }
        compose.onNodeWithText(text(R.string.help_tour_from_home)).assertExists()
        tap(R.string.help_report)
        compose.waitUntil(5_000) { file.length() > 0 }
        compose.onNodeWithText(text(R.string.help_report_saved)).assertExists()
        assertEquals("the report", file.readText())
        file.delete()
    }

    @Test
    fun aReportThatCannotBeWrittenIsSaid() {
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "report2.txt")
        val picker = FakePicker(Uri.fromFile(file))
        compose.setContent { picker.Around { HelpScreen({}, null, { error("no") }) } }
        tap(R.string.help_report)
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(text(R.string.help_report_failed))).fetchSemanticsNodes().isNotEmpty()
        }
        file.delete()
    }
}
