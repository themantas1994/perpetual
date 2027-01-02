package game.perpetual.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.back
import game.perpetual.app.screens.button
import game.perpetual.app.screens.fill
import game.perpetual.app.screens.inspector.INSPECTOR_LIST
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.screens.text
import game.perpetual.app.session.SaveSlot
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.inspect.describe
import game.perpetual.core.perpetual.setPerpetual
import game.perpetual.core.save.SaveHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The ways between the screens (spec 10.1), and that stage 4 offers nothing that has nothing behind it. */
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
        // The tool is called People too, and stands before the menu
        compose.onAllNodes(button(id)).apply { get(fetchSemanticsNodes().lastIndex).performScrollTo().performClick() }
        compose.waitForIdle()
    }

    private fun assertMap() = compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()

    /** A person of the fake world, who is in its newest picture too. */
    private fun person(): Int {
        val id = session.state.makeHuman()
        session.latest.set(
            Snapshot(16).also {
                it.humanId[0] = id
                it.humanTile[0] = 20
                it.humanCount = 1
            },
        )
        return id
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
            R.string.home_help to R.string.world_menu_help,
            R.string.debug_speed_test to R.string.debug_speed_test,
        )) {
            click(way)
            compose.onNodeWithText(text(title)).assertIsDisplayed()
            compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
            assertHome()
        }

        continueWorld()
        for ((way, title) in listOf(
            R.string.world_menu_chronicle to R.string.world_menu_chronicle,
            R.string.world_menu_people to R.string.world_menu_people,
            R.string.perpetuals_title to R.string.perpetuals_title,
            R.string.world_menu_tech_tree to R.string.tree_title,
            R.string.laws_title to R.string.laws_title,
            R.string.settings_title to R.string.settings_title,
            R.string.world_menu_help to R.string.world_menu_help,
        )) {
            menu(way)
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
        compose.onNodeWithTag(text(R.string.newworld_people)).assertExists()
        compose.onNodeWithTag(text(R.string.newworld_perpetuals)).assertExists()
        click(R.string.newworld_create)
        compose.waitForIdle()
        assertEquals(30 to 2, asked?.founders to asked?.perpetualFounders)
        compose.onNodeWithContentDescription(text(R.string.world_map)).assertIsDisplayed()
        compose.back()
        assertHome()
    }

    @Test
    fun whatStageFourHasIsOffered() {
        session.latest.set(Snapshot(16))
        compose.setContent { Screens() }
        compose.onNode(button(R.string.home_help)).assertExists()
        continueWorld()
        compose.onNodeWithContentDescription(text(R.string.world_stat_people_label, 0)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_stat_perpetuals_label, 0)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        compose.onNode(button(R.string.perpetuals_title)).assertExists()
        compose.onNode(button(R.string.world_menu_help)).assertExists()
        click(R.string.world_menu_map_modes)
        for (id in listOf(R.string.world_mode_deposit, R.string.world_mode_settlements, R.string.world_mode_knowledge)) {
            compose.onNode(button(id)).assertExists()
        }
        compose.onNode(button(R.string.world_done)).performClick()
        menu(R.string.settings_title)
        for (id in listOf(
            R.string.settings_news_line,
            R.string.settings_pause_discovery,
            R.string.settings_pause_perpetual_death,
            R.string.settings_pause_last_death,
            R.string.settings_confirm_end_life,
            R.string.settings_tile_editing,
            R.string.settings_palette,
            R.string.settings_tutorial_again,
        )) {
            compose.onNodeWithText(text(id)).assertExists()
        }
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
        compose.onNode(button(R.string.tool_people)).performClick()
        compose.onNode(button(R.string.tool_woman)).assertExists()
        compose.onNodeWithText(text(R.string.tool_perpetual)).assertExists()
        compose.onNode(button(R.string.tool_events)).performClick()
        compose.onNode(button(R.string.tool_storm)).assertExists()
    }

    @Test
    fun theFirstStepsAreOfferedMakeTheirWorldAndOpenIt() {
        compose.setContent { Screens() }
        click(R.string.tour_start)
        compose.waitForIdle()
        assertEquals(20260101L to 128, asked?.seed to asked?.side)
        assertMap()
        compose.back()
        assertHome()
    }

    @Test
    fun theFirstStepsCanBeRefused() {
        compose.setContent { Screens() }
        click(R.string.tour_no)
        compose.onNode(button(R.string.tour_start)).assertDoesNotExist()
    }

    @Test
    fun aPersonIsFoundInTheListOpenedAndFollowed() {
        val id = person()
        compose.setContent { Screens() }
        continueWorld()
        menu(R.string.world_menu_people)
        compose.onNodeWithContentDescription(text(R.string.people_follow, "Person $id")).performScrollTo().performClick()
        compose.onNodeWithText("Person $id").performClick()
        compose.waitForIdle()
        assertMap()
        assertTrue(session.calls.containsAll(listOf("pin $id true", "select ${Ref.Human(id)}")))

        val sign = compose.onNodeWithContentDescription(text(R.string.world_following_label, "Person $id"))
        sign.assertIsDisplayed().performClick()
        sign.assertDoesNotExist()
    }

    @Test
    fun aPerpetualIsFoundInTheirListOpenedAndFollowed() {
        val id = person()
        setPerpetual(session.state, id, true, session.context)
        compose.setContent { Screens() }
        continueWorld()
        menu(R.string.perpetuals_title)
        compose.onNodeWithText(text(R.string.perpetuals_search)).fill("person")
        compose.onNodeWithContentDescription(text(R.string.people_follow, "Person $id")).performScrollTo().performClick()
        compose.onNodeWithText("Person $id").performClick()
        compose.waitForIdle()
        assertMap()
        assertTrue(session.calls.containsAll(listOf("pin $id true", "select ${Ref.Human(id)}")))
        compose.onNodeWithContentDescription(text(R.string.world_following_label, "Person $id")).assertIsDisplayed()
    }

    @Test
    fun knowledgeIsGivenInTheTechTree() {
        val id = person()
        compose.setContent { Screens() }
        continueWorld()
        session.inspect.value = describe(session.state, Ref.Human(id))
        compose.onNodeWithTag(INSPECTOR_LIST).performScrollToNode(hasText(text(R.string.inspector_give)))
        compose.onNode(button(R.string.inspector_give)).performClick()
        compose.onNodeWithText(text(R.string.tree_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tree_search)).fill("spee")
        compose.onNodeWithText("Speech", substring = true).performClick()
        compose.onNodeWithText(text(R.string.tree_give, "Person $id")).performScrollTo().performClick()
        val sent = session.sent.single() as Command.GrantNode
        assertEquals(id to session.state.tree.node("speech").index, sent.human to sent.node)
    }

    @Test
    fun anEntryOfTheChronicleLeadsToItsPlace() {
        session.state.chronicle += SimEvent(1, EventKind.DISASTER, tile = 3, tag = "FLOOD", keep = true)
        compose.setContent { Screens() }
        continueWorld()
        menu(R.string.world_menu_chronicle)
        compose.onNodeWithText(text(R.string.event_disaster_flood)).performClick()
        compose.waitForIdle()
        assertMap()
    }

    @Test
    fun newsIsToldInSentences() {
        fun snapshot(vararg news: SimEvent) = Snapshot(16).also { it.news = news.toList() }
        session.latest.set(snapshot())
        compose.setContent { Screens() }
        continueWorld()
        compose.mainClock.advanceTimeBy(300)
        session.latest.set(snapshot(SimEvent(1, EventKind.DISASTER, tile = 3, tag = "FLOOD")))
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText(text(R.string.world_news, text(R.string.event_disaster_flood))).assertIsDisplayed()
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
