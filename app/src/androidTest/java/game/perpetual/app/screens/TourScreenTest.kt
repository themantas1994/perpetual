package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.help.FIRST_SEED
import game.perpetual.app.screens.help.FIRST_SIDE
import game.perpetual.app.screens.help.TourStep
import game.perpetual.app.screens.world.WorldScreen
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import org.junit.Assert.assertEquals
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
            tap(R.string.tour_skip)
        }
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
        assertEquals(true, settings.current.value.tutorialDone)
    }

    @Test
    fun startingTimeIsSeenAndTheTourCanBeEnded() {
        show(first)
        tap(R.string.tour_skip)
        tap(R.string.tour_skip)
        count(TourStep.TIME).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_speed_day_label)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        count(TourStep.WATER).assertIsDisplayed()
        tap(R.string.tour_end)
        assertEquals(true, settings.current.value.tutorialDone)
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
    }

    @Test
    fun anotherWorldHasNoTour() {
        show(makeState())
        compose.onNodeWithText(text(R.string.tour_skip)).assertDoesNotExist()
    }
}
