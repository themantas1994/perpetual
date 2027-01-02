package game.perpetual.app.screens.tree

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.back
import game.perpetual.app.screens.fill
import game.perpetual.app.screens.text
import game.perpetual.core.contracts.Command
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TreeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession(makeState())
    private val ona = session.state.makeHuman { slot ->
        name[slot] = "Ona"
        known[slot * 6] = 0b1
    }

    @Test
    fun anEraUnfoldsAndANodeIsGivenToThePerson() {
        compose.setContent { TreeScreen(session, {}, person = ona) }
        val era = text(R.string.tree_era_line, text(R.string.tree_era_stone), 1, 5)
        compose.onNodeWithText(text(R.string.tree_era_closed, era)).performClick()
        compose.onNodeWithText(text(R.string.tree_mark_nobody, "Speech")).performClick()
        compose.onNodeWithText(text(R.string.tree_give, "Ona")).performClick()
        val c = session.sent.single() as Command.GrantNode
        assertEquals(ona to 1, c.human to c.node)
        compose.back()
        compose.onNodeWithText(text(R.string.tree_search)).assertIsDisplayed()
    }

    @Test
    fun aNodeIsFoundByNameAndCanBeForgotten() {
        compose.setContent { TreeScreen(session, {}, person = ona) }
        compose.onNodeWithText(text(R.string.tree_search)).fill("gest")
        compose.onNodeWithText(text(R.string.tree_mark_living, "Gestures")).performClick()
        compose.onNodeWithText(text(R.string.tree_forget, "Ona")).performClick()
        assertEquals(0, (session.sent.single() as Command.ForgetNode).node)
        compose.onNodeWithText("Ona").performScrollTo().assertIsDisplayed()
    }
}
