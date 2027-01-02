package game.perpetual.app.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.map.MapCamera
import game.perpetual.app.map.MapTool
import game.perpetual.app.screens.world.ExtraTool
import game.perpetual.app.screens.world.WorldMenuItem
import game.perpetual.app.screens.world.WorldScreen
import game.perpetual.app.screens.world.tools.LifeState
import game.perpetual.app.screens.world.tools.lifeTool
import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldStats
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.save.SaveError
import game.perpetual.core.save.SaveHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WorldScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession()
    private val did = ArrayList<String>()
    private val life = ExtraTool(R.string.world_menu_people, MapTool.PLACE, { _, _ -> }, { _, _ -> })

    private val camera = MapCamera()

    private fun show(menu: Set<WorldMenuItem> = WorldMenuItem.entries.toSet(), picker: FakePicker = FakePicker(null)) = compose.setContent {
        picker.Around {
            WorldScreen(session, FakeSettings(), "w-a", {
                did += "home"
            }, { did += it.name }, menu = menu, extraTools = listOf(life), camera = camera)
        }
    }

    private fun menu(id: Int) {
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        compose.onNode(button(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun snapshot(vararg news: SimEvent) = Snapshot(16).also {
        it.tick = 211 * 365 + 100
        it.stats = WorldStats(4102, 0, 2, 0, 11_300, 0, 0)
        it.news = news.toList()
    }

    @Test
    fun theSpeedBarSetsAndShowsTheSpeed() {
        show()
        for ((speed, label) in listOf(
            Speed.DAY to R.string.world_speed_day_label,
            Speed.WEEK to R.string.world_speed_week_label,
            Speed.MONTH to R.string.world_speed_month_label,
            Speed.MAX to R.string.world_speed_max_label,
            Speed.PAUSED to R.string.world_speed_pause_label,
        )) {
            compose.onNodeWithContentDescription(text(label)).performClick().assertIsSelected()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            assertEquals(speed, session.status.value.speed)
        }
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun spaceTheNumbersAndCtrlZWorkAsSoonAsTheMapIsThere() {
        session.latest.set(snapshot())
        show()
        compose.waitForIdle()
        val map = compose.onNodeWithContentDescription(text(R.string.world_map))
        map.performKeyInput { pressKey(Key.Three) }
        compose.waitForIdle()
        assertEquals(Speed.MONTH, session.status.value.speed)
        map.performKeyInput { pressKey(Key.Spacebar) }
        compose.waitForIdle()
        assertEquals(Speed.PAUSED, session.status.value.speed)
        map.performKeyInput { pressKey(Key.Spacebar) }
        compose.waitForIdle()
        assertEquals(Speed.MONTH, session.status.value.speed)
        map.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
        compose.waitForIdle()
        assertEquals(listOf<Command>(Command.UndoPaint), session.sent)
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun theNearestPersonAndSettlementAreFoundWithoutSeeingTheMap() {
        session.latest.set(snapshot())
        show()
        compose.waitUntil(10_000) { camera.view != null }
        val map = compose.onNodeWithContentDescription(text(R.string.world_map))
        map.performCustomAccessibilityActionWithLabel(text(R.string.world_nearest_person))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.world_nobody)).assertIsDisplayed()
        map.performCustomAccessibilityActionWithLabel(text(R.string.world_nearest_settlement))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.world_no_settlement)).assertIsDisplayed()
        val id = session.state.makeHuman { tile[it] = 33 }
        map.performCustomAccessibilityActionWithLabel(text(R.string.world_nearest_person))
        compose.waitUntil(10_000) { "select ${Ref.Human(id)}" in session.calls }
        compose.waitUntil(10_000) { camera.centre == 33 }
    }

    @Test
    fun theDateAndTheCountsAreShownWithZoomButtons() {
        session.latest.set(snapshot())
        show()
        compose.onNodeWithText(text(R.string.world_date, 212, text(R.string.world_season_spring))).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_stat_people_label, 4102)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_stat_perpetuals_label, 2)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_stat_animals_label, 11_300)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.world_zoom_in)).performClick()
        compose.onNodeWithContentDescription(text(R.string.world_zoom_out)).performClick()
    }

    @Test
    fun whenNobodyIsLeftTheWaitingSoulsAreToldOf() {
        session.latest.set(Snapshot(16).also { it.stats = WorldStats(0, 0, 0, 2, 0, 0, 0) })
        show()
        compose.onNodeWithText("2 souls are waiting.").assertIsDisplayed()
    }

    @Test
    fun newNewsIsShownForAWhile() {
        session.latest.set(snapshot())
        show()
        compose.waitForIdle()
        session.latest.set(snapshot(SimEvent(1, EventKind.EXTINCTION, tile = 3)))
        compose.mainClock.advanceTimeBy(300)
        val line = text(R.string.world_news, text(R.string.event_extinction, text(R.string.event_something)))
        compose.onNodeWithText(line).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(4_500)
        compose.onNodeWithText(line).assertDoesNotExist()
    }

    @Test
    fun toolsTurnOnAndBackTurnsThemOffThenLeaves() {
        show()
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.onNodeWithText(text(R.string.world_painting)).assertIsDisplayed()
        compose.onNode(button(R.string.world_menu_people)).performClick()
        compose.onNodeWithText(text(R.string.world_placing)).assertIsDisplayed()
        compose.onNode(button(R.string.world_tool_look)).performClick()
        compose.onNodeWithText(text(R.string.world_placing)).assertDoesNotExist()
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.back()
        compose.onNodeWithText(text(R.string.world_painting)).assertDoesNotExist()
        compose.back()
        assertEquals(listOf("save w-a", "stop"), session.calls)
        assertEquals(listOf("home"), did)
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun aTapWithThePaintToolPaintsOnceAndWithoutAToolItInspects() {
        session.latest.set(snapshot())
        show()
        compose.waitUntil(10_000) { camera.view != null }
        val map = compose.onNodeWithContentDescription(text(R.string.world_map))
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.waitForIdle()
        map.performTouchInput { click(center) }
        compose.waitUntil(10_000) { session.sent.isNotEmpty() }
        compose.waitForIdle()
        assertEquals(1, session.sent.size)
        assertTrue(camera.centre in (session.sent.single() as Command.Paint).tiles)
        assertEquals(emptyList<String>(), session.calls)

        compose.onNode(button(R.string.world_tool_look)).performClick()
        compose.waitForIdle()
        map.performTouchInput { click(center) }
        compose.waitUntil(10_000) { session.calls.isNotEmpty() }
        map.performCustomAccessibilityActionWithLabel(text(R.string.world_what_is_here))
        assertEquals(List(2) { "select ${Ref.Tile(camera.centre)}" }, session.calls)
        assertEquals(1, session.sent.size)
    }

    @Test
    fun theLifeToolPlacesTheChosenAnimalsWhereTheMapIsTapped() {
        session.latest.set(snapshot())
        for ((id, name) in listOf("Deer", "Wolf").withIndex()) {
            session.state.animalSpecies += AnimalSpecies(
                id, name, -1, IntArray(0), IntArray(0), 5f, 5f, 6, 1, 200, 500, 5_000, Habitat.LAND, false, 0.1f, FloatArray(5),
            )
        }
        val state = LifeState()
        compose.setContent { WorldScreen(session, FakeSettings(), "w-a", {}, {}, extraTools = listOf(lifeTool(state)), camera = camera) }
        compose.waitUntil(10_000) { camera.view != null }
        val map = compose.onNodeWithContentDescription(text(R.string.world_map))
        compose.onNode(button(R.string.world_tool_life)).performClick()
        compose.onNodeWithText("Wolf").performScrollTo().performClick().assertIsSelected()
        compose.slide(text(R.string.world_life_count), 25f)
        compose.waitForIdle()
        map.performTouchInput { click(center) }
        compose.waitUntil(10_000) { session.sent.isNotEmpty() }
        val c = session.sent.single() as Command.SpawnAnimals
        assertEquals(listOf(1, camera.centre, 25), listOf(c.species, c.tile, c.count))

        // A new one is made on the spot and chosen
        session.result = CommandResult.Ok(0)
        compose.onNode(button(R.string.laws_new_animal)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.laws_name)).fill("Elk")
        compose.onNode(button(R.string.laws_apply)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("Elk", (session.sent.last() as Command.DefineAnimal).species.name)
        assertEquals(0, state.species)
        compose.onNode(button(R.string.world_done)).performScrollTo().performClick()
        compose.onNode(button(R.string.laws_new_animal)).assertDoesNotExist()
    }

    @Test
    fun aRefusedCommandShowsItsReason() {
        session.result = CommandResult.Refused(Refusal.NOTHING_TO_UNDO)
        show()
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.onNode(button(R.string.world_undo)).performScrollTo().performClick()
        assertEquals(listOf<Command>(Command.UndoPaint), session.sent)
        compose.onNodeWithText(text(R.string.world_refused_nothing_to_undo)).assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.world_refused_nothing_to_undo)).assertDoesNotExist()
    }

    @Test
    fun menuEntriesOpenSaveAndLeave() {
        show()
        for (id in listOf(
            R.string.world_menu_chronicle,
            R.string.world_menu_tech_tree,
            R.string.laws_title,
            R.string.settings_title,
            R.string.world_menu_help,
        )) {
            menu(id)
        }
        // The extra tool is called People too, so the menu's entry comes second
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        compose.onAllNodes(button(R.string.world_menu_people)).apply { get(fetchSemanticsNodes().lastIndex).performClick() }
        compose.waitForIdle()
        assertEquals(listOf("CHRONICLE", "TECH_TREE", "WORLD_LAWS", "SETTINGS", "HELP", "PEOPLE"), did)
        menu(R.string.world_menu_save)
        compose.onNodeWithText(text(R.string.world_saved)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.home_ok)).performClick()
        menu(R.string.world_menu_home)
        assertEquals(listOf("save w-a", "save w-a", "stop"), session.calls)
    }

    @Test
    fun entriesWithNothingBehindThemAreLeftOut() {
        show(menu = setOf(WorldMenuItem.HOME))
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        compose.onNodeWithText(text(R.string.world_menu_chronicle)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.world_menu_home)).assertIsDisplayed()
    }

    @Test
    fun mapModesAreSet() {
        show()
        menu(R.string.world_menu_map_modes)
        compose.onNode(button(R.string.world_mode_deposit)).performScrollTo().performClick()
        compose.onNode(button(R.string.newworld_deposit_tin)).performScrollTo().performClick()
        compose.onNode(button(R.string.world_done)).performClick()
        assertEquals(listOf("setMapMode DEPOSIT COPPER", "setMapMode DEPOSIT TIN"), session.calls)
    }

    @Test
    fun theWorldIsExported() {
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "export.ppw")
        val picker = FakePicker(Uri.fromFile(file))
        show(picker = picker)
        menu(R.string.world_menu_export)
        compose.waitUntil(5_000) { "export" in session.calls }
        assertEquals(listOf<Any?>("w-a.ppw"), picker.asked)
        file.delete()
    }

    @Test
    fun aFailedSaveKeepsTheWorldOpen() {
        session.outcome = SaveOutcome.Failed(SaveError.IO, bytesNeeded = 3_000_000)
        show()
        menu(R.string.world_menu_home)
        compose.onNodeWithText(
            text(R.string.world_save_failed, text(R.string.world_save_error_io)) + "\n" + text(R.string.world_space_needed, 3),
        ).assertIsDisplayed()
        assertTrue(did.isEmpty())
        compose.onNodeWithText(text(R.string.home_ok)).performClick()
        compose.onNodeWithText(text(R.string.home_ok)).assertDoesNotExist()
    }

    @Test
    fun aFailedAutosaveIsReportedOnce() {
        val failed = SaveOutcome.Failed(SaveError.IO)
        session.status.value = SessionStatus(Speed.PAUSED, Heat.NONE, 60, saveFailed = failed)
        show()
        val line = text(R.string.world_save_failed, text(R.string.world_save_error_io))
        compose.onNodeWithText(line).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.home_ok)).performClick()
        compose.onNodeWithText(line).assertDoesNotExist()
    }

    @Test
    fun reopeningLoadsThisWorldsAutosaveNotAnothers() {
        session.state.name = "Home"
        val seed = session.state.spec.seed
        fun save(slot: String, name: String) = SaveSlot(slot, SaveHeader(name, 0, seed, 128, 0, "0.1.0", 1, 0))
        session.saved = listOf(save("auto-1", "Away"), save("auto-2", "Home"), save("auto-3", "Home"))
        session.status.value = SessionStatus(Speed.PAUSED, Heat.NONE, 60, crashedAt = 365)
        show()
        compose.onNodeWithText(text(R.string.world_reopen_autosave)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("load auto-2 false"), session.calls)
    }

    @Test
    fun afterAFaultTheErrorReportCanBeExported() {
        session.status.value = SessionStatus(Speed.PAUSED, Heat.NONE, 60, crashedAt = 365)
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "crash-report.txt")
        val picker = FakePicker(Uri.fromFile(file))
        compose.setContent {
            picker.Around { WorldScreen(session, FakeSettings(), "w-a", {}, {}, errorReport = { it.write("the report".toByteArray()) }) }
        }
        compose.onNodeWithText(text(R.string.help_report)).performClick()
        compose.waitUntil(5_000) { file.length() > 0 }
        assertEquals("the report", file.readText())
        compose.onNodeWithText(text(R.string.help_report_saved)).assertExists()
        file.delete()
    }

    @Test
    fun theInspectorTakesTheToolSheetsPlace() {
        show()
        compose.onNode(button(R.string.world_tool_paint)).performClick()
        compose.onNode(button(R.string.world_undo)).assertExists()
        session.inspect.value = InspectView(Ref.Tile(0), "", emptyList(), false)
        compose.onNode(button(R.string.world_undo)).assertDoesNotExist()
        session.inspect.value = null
        compose.onNode(button(R.string.world_undo)).assertExists()
    }

    @Test
    fun aWorldThatStoppedIsNotSaved() {
        session.status.value = SessionStatus(Speed.PAUSED, Heat.SEVERE, 30, crashedAt = 365)
        show()
        compose.onNodeWithText(text(R.string.world_crashed, 2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.debug_file)).performClick()
        assertEquals(listOf("DEBUG_FILE"), did)
        compose.onNodeWithText(text(R.string.world_reopen_autosave)).performClick()
        compose.onNodeWithText(text(R.string.world_crashed, 2) + "\n" + text(R.string.world_reopen_failed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.world_menu_home)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("stop"), session.calls)
    }
}
