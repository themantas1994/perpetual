package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.newworld.NewWorldContent
import game.perpetual.app.screens.newworld.NewWorldForm
import game.perpetual.app.screens.newworld.NewWorldState
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NewWorldScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val made = CompletableDeferred<Unit>()
    private var preview = CompletableDeferred(Unit)
    private val maker = object : WorldMaker {
        override suspend fun preview(spec: WorldSpec): SimState {
            preview.await()
            return makeState()
        }

        override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState {
            onProgress(0.5f)
            made.await()
            return makeState()
        }
    }
    private val state = NewWorldState(FakeSession(), maker, MainScope(), NewWorldForm(name = "Home", seed = "1"))
    private val did = ArrayList<String>()

    private fun show() = compose.setContent { NewWorldContent(state, lowMemory = true, { did += "created" }, { did += "back" }) }

    @Test
    fun everyFieldChangesTheForm() {
        show()
        compose.onNodeWithText(text(R.string.newworld_name)).fill("Away")
        compose.onNodeWithText(text(R.string.newworld_seed)).fill("42")
        compose.onNodeWithText("256").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.newworld_low_memory)).assertIsDisplayed()
        compose.slide(text(R.string.newworld_people), 10f)
        compose.slide(text(R.string.newworld_perpetuals), 3f)
        compose.onNode(button(R.string.newworld_start_blank)).performScrollTo().performClick()
        compose.onNodeWithTag(text(R.string.newworld_people)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.newworld_blank_people)).assertExists()
        compose.onNode(button(R.string.newworld_more)).performScrollTo().performClick()
        compose.slide(text(R.string.newworld_sea), 0.6f)
        compose.slide(text(R.string.newworld_latitude), 3f)
        compose.slide(text(R.string.newworld_richness), 2f)
        compose.slide(text(R.string.laws_oxygen), 4f)
        compose.slide(text(R.string.laws_carbon_dioxide), 3f)
        compose.slide(text(R.string.laws_air_poison), 1f)
        compose.slide(text(R.string.laws_warmth), 5f)
        compose.slide(text(R.string.laws_rain), 6f)
        compose.waitForIdle()
        val form = state.form
        assertEquals(listOf("Away", "42", 256, true), listOf(form.name, form.seed, form.side, form.blank))
        assertEquals(listOf(0.6f, 3f, 2f), listOf(form.seaLevel, form.latitude, form.richness))
        assertEquals(listOf(4f, 3f, 1f, 5f, 6f), form.air.run { listOf(oxygen, carbonDioxide, poison, warmth, rain) })
        assertEquals(10 to 3, form.founders to form.perpetuals)
        compose.onNode(button(R.string.newworld_random_seed)).performScrollTo().performClick()
        compose.waitForIdle()
        assertNotEquals("42", state.form.seed)
        for (side in listOf(128, 192)) {
            compose.onNodeWithText(side.toString()).performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(side, state.form.side)
        }
        compose.onNode(button(R.string.newworld_start_random)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, state.form.blank)
        compose.onNode(button(R.string.newworld_less)).performScrollTo().performClick()
        compose.onNodeWithTag(text(R.string.newworld_latitude)).assertDoesNotExist()
    }

    @Test
    fun theFirstPreviewMovesNothing() {
        preview = CompletableDeferred()
        show()
        val create = compose.onNode(button(R.string.newworld_create)).performScrollTo()
        val before = create.getUnclippedBoundsInRoot()
        preview.complete(Unit)
        compose.waitForPreview()
        compose.onNodeWithText(text(R.string.newworld_deposits_none, ""), substring = true).assertExists()
        assertEquals(before, create.getUnclippedBoundsInRoot())
    }

    @Test
    fun aWorldInTheMakingCanBeGivenUp() {
        show()
        for (giveUp in listOf({ compose.onNode(button(R.string.home_cancel)).performClick() }, { compose.back() })) {
            compose.onNode(button(R.string.newworld_create)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.newworld_growing)).assertIsDisplayed()
            compose.onNodeWithText(text(R.string.newworld_percent, 50)).assertIsDisplayed()
            giveUp()
            compose.onNodeWithText(text(R.string.newworld_creating)).assertDoesNotExist()
        }
        compose.onNode(button(R.string.newworld_create)).performScrollTo().assertIsDisplayed()
        assertEquals(emptyList<String>(), did)
    }

    @Test
    fun creatingShowsProgressAndThenOpensTheWorld() {
        show()
        compose.onNode(button(R.string.newworld_create)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.newworld_creating)).assertIsDisplayed()
        made.complete(Unit)
        compose.waitForIdle()
        assertEquals(listOf("created"), did)
    }

    @Test
    fun whenTheOpenWorldHasToStayTheReasonIsShown() {
        val full = object : FakeSession() {
            override fun start(state: SimState) {
                val failed = SaveOutcome.Failed(SaveError.IO, bytesNeeded = 3_000_000)
                status.value = SessionStatus(Speed.PAUSED, Heat.NONE, 60, saveFailed = failed)
            }
        }
        val refused = NewWorldState(full, maker, MainScope(), NewWorldForm(name = "Home", seed = "1"))
        made.complete(Unit)
        compose.setContent { NewWorldContent(refused, lowMemory = false, { did += "created" }, {}) }
        compose.onNode(button(R.string.newworld_create)).performScrollTo().performClick()
        compose.waitForIdle()
        val why = text(R.string.world_save_error_io) + "\n" + text(R.string.world_space_needed, 3)
        compose.onNodeWithText(text(R.string.newworld_refused, why)).performScrollTo().assertIsDisplayed()
        assertEquals(emptyList<String>(), did)
    }

    @Test
    fun aWorldWithoutANameCannotBeMadeAndBackLeaves() {
        show()
        compose.onNodeWithText(text(R.string.newworld_name)).fill("")
        compose.onNode(button(R.string.newworld_create)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.settings_back)).performScrollTo().performClick()
        assertEquals(listOf("back"), did)
    }
}
