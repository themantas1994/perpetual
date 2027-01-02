package game.perpetual.app.screens.people

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.button
import game.perpetual.app.screens.fill
import game.perpetual.app.screens.text
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.Ref
import game.perpetual.core.fixtures.makeFullState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PeopleScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Ona (101) is a Perpetual who was once Tarek; Bero (402) is a soul on the way into a child, Lumi (403) one that waits. */
    private val session = FakeSession(
        makeFullState().apply {
            pins.clear()
            souls.first { it.id == 401 }.pastLives.apply {
                clear()
                add(PastLife("Tarek", 1, 2, 3, DeathCause.COLD))
            }
        },
    )
    private val opened = ArrayList<Ref>()

    private fun search() = compose.onNodeWithText(text(R.string.perpetuals_search))

    @Test
    fun aPerpetualIsFoundByAFormerNameAndFollowedFromTheList() {
        val followed = ArrayList<Pair<Int, Boolean>>()
        compose.setContent {
            PerpetualsScreen(session, { opened += it }, {}, onFollow = { human, on -> followed += human to on })
        }
        search().fill("tarek")
        compose.onNodeWithText("Bero").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.people_follow, "Ona")).performClick()
        compose.onNodeWithText("Ona").performClick()
        assertEquals(listOf("pin 101 true"), session.calls)
        assertEquals(listOf(101 to true), followed)
        assertEquals(listOf<Ref>(Ref.Human(101)), opened)
    }

    @Test
    fun aSoulIsRemovedOnlyAfterAsking() {
        compose.setContent { PerpetualsScreen(session, { opened += it }, {}) }
        search().fill("Bero")
        compose.onNodeWithContentDescription(text(R.string.people_remove_soul_label, "Bero")).assertDoesNotExist()
        search().fill("Lumi")
        val remove = compose.onNodeWithContentDescription(text(R.string.people_remove_soul_label, "Lumi"))
        remove.performClick()
        compose.onNode(button(R.string.home_cancel)).performClick()
        assertEquals(0, session.sent.size)
        remove.performClick()
        // The row's button reads the same, so the answer is looked for in the dialog
        compose.onNode(button(R.string.people_remove_soul) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(403, (session.sent.single() as Command.RemoveSoul).soul)
    }

    @Test
    fun peopleAreFilteredAndOpened() {
        compose.setContent { PeopleScreen(session, { opened += it }, {}) }
        compose.onNodeWithTag(PEOPLE_LIST).performScrollToNode(hasText(text(R.string.people_waiting)))
        compose.onNodeWithText(text(R.string.people_waiting)).assertIsDisplayed()
        compose.onNodeWithTag(PEOPLE_LIST).performScrollToNode(hasText(text(R.string.people_filter_sick)))
        compose.onNode(button(R.string.people_filter_sick)).performClick()
        compose.onNodeWithText(text(R.string.people_waiting)).assertDoesNotExist()
        compose.onNodeWithTag(PEOPLE_LIST).performScrollToNode(hasText("Ona"))
        compose.onNodeWithText("Ona").performClick()
        assertEquals(listOf<Ref>(Ref.Human(101)), opened)
    }

    /** A phone of the size of a Galaxy S22 Ultra with the text at 200 % (spec 10.11). */
    @Test
    fun theListWorksWithLargeText() {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(384.dp, 824.dp)) then DeviceConfigurationOverride.FontScale(2f),
            ) { PerpetualsScreen(session, { opened += it }, {}) }
        }
        compose.onNodeWithTag(PERPETUALS_LIST).performScrollToNode(hasText("Ona"))
        compose.onNodeWithContentDescription(text(R.string.people_follow, "Ona"))
            .assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }
}
