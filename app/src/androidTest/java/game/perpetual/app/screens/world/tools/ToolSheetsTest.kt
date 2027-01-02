package game.perpetual.app.screens.world.tools

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.button
import game.perpetual.app.screens.slide
import game.perpetual.app.screens.text
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.Sex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolSheetsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession()

    @Test
    fun thePeopleSheetChoosesWhoIsPlaced() {
        val state = PlaceState()
        compose.setContent { PeopleSheet(state, {}) }
        compose.onNode(button(R.string.tool_man)).performClick()
        compose.slide(text(R.string.tool_age), 40f)
        compose.onNode(button(R.string.tool_perpetual)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(Sex.M, 40, true), listOf(state.sex, state.age, state.perpetual))
        // The game chooses the age of a Perpetual, so the slider gives way to saying it
        compose.onNodeWithTag(text(R.string.tool_age)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tool_perpetual_age, 20)).assertExists()
    }

    @Test
    fun aDroughtIsAskedAboutFirst() {
        val state = EventState()
        compose.setContent { EventsSheet(CommandSender(session), state, {}) }
        compose.onNode(button(R.string.tool_drought)).performClick()
        compose.onNode(button(R.string.tool_start_drought)).performScrollTo().performClick()
        compose.onNode(button(R.string.home_cancel)).performClick()
        assertEquals(0, session.sent.size)
    }

    @Test
    fun aDroughtStartsWhenAnswered() {
        val state = EventState().apply {
            kind = DisasterKind.DROUGHT
            asked = 9
        }
        compose.setContent { EventsSheet(CommandSender(session), state, {}) }
        compose.onNode(button(R.string.tool_start_drought) and hasAnyAncestor(isDialog())).performClick()
        val c = session.sent.single() as Command.Disaster
        assertEquals(DisasterKind.DROUGHT to 9, c.kind to c.tile)
    }
}
