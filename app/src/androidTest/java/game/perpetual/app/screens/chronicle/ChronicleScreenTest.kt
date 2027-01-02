package game.perpetual.app.screens.chronicle

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.button
import game.perpetual.app.screens.text
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.fixtures.makeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChronicleScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession(
        makeState().apply {
            chronicle += SimEvent(5, EventKind.DISCOVERY, actor = 1, tile = 33, tag = "make-fire", actorName = "Ona", keep = true)
            chronicle += SimEvent(9, EventKind.KNOWLEDGE_LOST, tag = "speech", keep = true)
            repeat(60) { chronicle += SimEvent(400 + it, EventKind.WORLD_EMPTY, keep = true) }
        },
    )
    private val went = ArrayList<Int>()
    private val found = "Ona discovered make fire."

    @Test
    fun anEntryGoesToItsPlaceAndTheFiltersHideTheRest() {
        compose.setContent { ChronicleScreen(session, { went += it }, {}) }
        compose.onNode(button(R.string.chronicle_filter_firsts)).performClick()
        compose.onNodeWithText(found).performClick()
        assertEquals(listOf(33), went)
        compose.onNode(button(R.string.chronicle_filter_losses)).performClick()
        compose.onNodeWithText(found).assertDoesNotExist()
        compose.onNode(button(R.string.chronicle_filter_disasters)).performClick()
        compose.onNodeWithText(text(R.string.chronicle_empty)).assertIsDisplayed()
    }

    @Test
    fun itOpensAtTheEntryAboutSomethingGone() {
        compose.setContent { ChronicleScreen(session, { went += it }, {}, about = Ref.Human(1)) }
        compose.onNodeWithText(found).assertIsDisplayed()
    }
}
