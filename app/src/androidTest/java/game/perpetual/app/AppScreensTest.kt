package game.perpetual.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.back
import game.perpetual.app.screens.button
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.screens.text
import game.perpetual.app.session.SaveSlot
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The ways between the screens (spec 10.1), and that stage 2 offers nothing that has nothing behind it. */
@RunWith(AndroidJUnit4::class)
class AppScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession().apply { saved = listOf(SaveSlot("w-a", SaveHeader("Ireka", 0, 7, 128, 0, "0.1.0", 1, 0))) }
    private var asked: WorldSpec? = null
    private val maker = object : WorldMaker {
        override suspend fun preview(spec: WorldSpec): SimState = makeState()

        override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState = makeState().also { asked = spec }
    }
    private var newProcess = true
    private var debugFiles = 0

    @Composable
    private fun Screens() = AppScreens(
        session,
        FakeSettings(),
        maker,
        newProcess = { newProcess.also { newProcess = false } },
        onDebugFile = { debugFiles++ },
        onSpeedResult = {},
    )

    private fun click(id: Int) = compose.onNode(button(id)).performScrollTo().performClick()

    private fun menu(id: Int) {
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        click(id)
        compose.waitForIdle()
    }

    private fun assertHome() = compose.onNode(button(R.string.home_new_world)).assertIsDisplayed()

    private fun continueWorld() {
        compose.onNodeWithText(text(R.string.home_continue)).performClick()
        compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()
    }

    @Test
    fun everyScreenOpensAndLeadsBack() {
        compose.setContent { Screens() }
        for ((way, title) in listOf(
            R.string.home_new_world to R.string.newworld_title,
            R.string.home_saved_worlds to R.string.home_saved_worlds_title,
            R.string.home_settings to R.string.settings_title,
            R.string.debug_speed_test to R.string.debug_speed_test,
        )) {
            click(way)
            compose.onNodeWithText(text(title)).assertIsDisplayed()
            compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
            assertHome()
        }

        continueWorld()
        for (title in listOf(R.string.laws_title, R.string.settings_title)) {
            menu(title)
            compose.onNodeWithText(text(title)).assertIsDisplayed()
            compose.back()
            compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()
        }
        compose.back()
        assertHome()
        assertEquals(listOf("load w-a false", "setMapMode NORMAL null", "save w-a", "stop"), session.calls)
    }

    @Test
    fun aNewWorldOpensAndBackLeadsHomeNotToTheForm() {
        compose.setContent { Screens() }
        click(R.string.home_new_world)
        compose.onNodeWithText(text(R.string.newworld_people), substring = true).assertDoesNotExist()
        click(R.string.newworld_create)
        compose.waitForIdle()
        assertEquals(0, asked?.founders)
        compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()
        compose.back()
        assertHome()
    }

    @Test
    fun whatStageTwoDoesNotHaveIsNotOffered() {
        compose.setContent { Screens() }
        compose.onNode(button(R.string.home_help)).assertDoesNotExist()
        continueWorld()
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        for (id in listOf(
            R.string.world_menu_chronicle,
            R.string.world_menu_people,
            R.string.world_menu_tech_tree,
            R.string.world_menu_help,
        )) {
            compose.onNode(button(id)).assertDoesNotExist()
        }
        click(R.string.world_menu_map_modes)
        compose.onNode(button(R.string.world_mode_deposit)).assertExists()
        compose.onNode(button(R.string.world_mode_settlements)).assertDoesNotExist()
        compose.onNode(button(R.string.world_mode_knowledge)).assertDoesNotExist()
        compose.onNode(button(R.string.world_done)).performClick()
        menu(R.string.settings_title)
        compose.onNodeWithText(text(R.string.settings_news_line)).assertDoesNotExist()
        compose.back()
        menu(R.string.laws_title)
        for (id in listOf(R.string.laws_tab_land, R.string.laws_tab_plants, R.string.laws_tab_animals)) {
            compose.onNode(button(id)).assertIsDisplayed()
        }
        compose.back()
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.onNode(button(R.string.world_paint_water)).assertExists()
        compose.onNode(button(R.string.world_paint_plants)).assertExists()
        compose.onNode(button(R.string.world_tool_life)).performClick()
        compose.onNode(button(R.string.laws_new_animal)).assertExists()
        compose.onNode(button(R.string.world_menu_people)).assertDoesNotExist()
    }

    @Test
    fun newsWaitsUntilItHasSentences() {
        fun snapshot(vararg news: SimEvent) = Snapshot(16).also { it.news = news.toList() }
        session.latest.set(snapshot())
        compose.setContent { Screens() }
        continueWorld()
        compose.mainClock.advanceTimeBy(300)
        session.latest.set(snapshot(SimEvent(1, EventKind.DISASTER, tile = 3, tag = "FLOOD")))
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText(EventKind.DISASTER.name, substring = true).assertDoesNotExist()
    }

    @Test
    fun theDebugFileIsOfferedAtHomeAndInTheWorld() {
        compose.setContent { Screens() }
        click(R.string.debug_file)
        continueWorld()
        menu(R.string.debug_file)
        assertEquals(2, debugFiles)
    }

    @Test
    fun aRotationStaysInTheWorldAndANewProcessBeginsAtHome() {
        val tester = StateRestorationTester(compose)
        tester.setContent { Screens() }
        continueWorld()

        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()

        newProcess = true
        tester.emulateSavedInstanceStateRestore()
        assertHome()
    }
}
