package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.map.MapCamera
import game.perpetual.app.screens.help.FIRST_SEED
import game.perpetual.app.screens.help.FIRST_SIDE
import game.perpetual.app.screens.help.TourStep
import game.perpetual.app.screens.world.WorldScreen
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The first steps on the map (spec 10.12). */
@RunWith(AndroidJUnit4::class)
class TourScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val first = SimState(makeState(FIRST_SIDE).spec.copy(seed = FIRST_SEED), fixtureTree)
    private val settings = FakeSettings()

    private fun count(step: TourStep) = compose.onNodeWithText(text(R.string.tour_count, step.ordinal + 1, TourStep.entries.size))

    private fun tap(id: Int) {
        compose.onNode(button(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** For what does not scroll, as the two buttons of the card. */
    private fun press(id: Int) {
        compose.onNode(button(id)).performClick()
        compose.waitForIdle()
    }

    private fun show(state: SimState) {
        val session = FakeSession(state)
        compose.setContent { WorldScreen(session, settings, "w-a", {}, {}) }
        compose.waitForIdle()
    }

    @Test
    fun everyStepIsShownAndSkippedAndTheTourDoesNotComeBack() {
        show(first)
        for (step in TourStep.entries) {
            count(step).assertIsDisplayed()
            press(R.string.tour_skip)
        }
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
        assertEquals(true, settings.current.value.tutorialDone)
    }

    @Test
    fun startingTimeIsSeenAndTheTourCanBeEnded() {
        show(first)
        press(R.string.tour_skip)
        press(R.string.tour_skip)
        count(TourStep.TIME).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_speed_day_label)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        count(TourStep.WATER).assertIsDisplayed()
        press(R.string.tour_end)
        assertEquals(true, settings.current.value.tutorialDone)
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
    }

    private fun map() = compose.onNodeWithContentDescription(text(R.string.world_map))

    /**
     * Opens Paint in the water step on a window of this size with text at 200% (spec 10.11), and checks that the card leaves the
     * map alone: both its buttons show whole and off the map, the map is as large as without the card, and a stroke reaches it.
     */
    private fun theCardLeavesTheMapAlone(window: DpSize) {
        val session = FakeSession(first)
        session.latest.set(Snapshot(16))
        val camera = MapCamera()
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(window) then DeviceConfigurationOverride.FontScale(2f),
            ) { WorldScreen(session, settings, "w-a", {}, {}, camera = camera) }
        }
        compose.waitUntil(10_000) { camera.view != null }
        repeat(TourStep.WATER.ordinal) { press(R.string.tour_skip) }
        count(TourStep.WATER).assertExists()
        press(R.string.world_tool_paint)
        tap(R.string.world_paint_water)
        tap(R.string.world_remove_water)

        val map = map().fetchSemanticsNode().boundsInRoot
        for (id in listOf(R.string.tour_skip, R.string.tour_end)) {
            val node = compose.onNode(button(id)).assertIsDisplayed().fetchSemanticsNode()
            val shown = node.boundsInRoot
            assertTrue("${text(id)} is cut off: $shown of ${node.size}", shown.height >= node.size.height - 1)
            assertFalse("${text(id)} at $shown stands over the map at $map", shown.overlaps(map))
        }
        map().performTouchInput { click(center) }
        compose.waitUntil("the stroke reaches the map", 10_000) { session.sent.any { it is Command.PaintWater } }

        press(R.string.tour_end)
        assertEquals(map().fetchSemanticsNode().boundsInRoot.height, map.height, 1f)
    }

    @Test
    fun theStepLeavesTheMapInReachOnAnUprightPhoneAtLargeText() = theCardLeavesTheMapAlone(DpSize(384.dp, 750.dp))

    @Test
    fun theStepLeavesTheMapInReachOnASidewaysPhoneAtLargeText() = theCardLeavesTheMapAlone(DpSize(800.dp, 360.dp))

    @Test
    fun anotherWorldHasNoTour() {
        show(makeState())
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
    }
}
