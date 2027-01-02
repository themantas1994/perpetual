package game.perpetual.app

import android.content.Context
import android.os.Process
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.screens.button
import game.perpetual.app.screens.fill
import game.perpetual.app.screens.inspector.INSPECTOR_LIST
import game.perpetual.app.screens.laws.AirValue
import game.perpetual.app.screens.text
import game.perpetual.app.screens.waitForPreview
import game.perpetual.app.session.Speed
import game.perpetual.app.session.ThreadedSimSession
import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.stateHash
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * T-UI-1: new world with its plants, animals and people, run, inspect, follow, edit, save, the process is killed, continue.
 * [ProcessDeathTest] says how the two tests come to have a killed process between them.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StoryTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val files = ApplicationProvider.getApplicationContext<Context>().filesDir
    private val worlds = File(files, "worlds")
    private val note = File(files, "story")

    private fun ActivityScenario<MainActivity>.game(): GameModel {
        lateinit var game: GameModel
        onActivity { game = it.game }
        return game
    }

    private fun <T> ThreadedSimSession.read(what: (SimState) -> T): T = runBlocking { query { s, _ -> what(s) } }

    private fun SimState.grassInTheMiddle() = plants[MIDDLE * Limits.MAX_PLANT_SPECIES].toInt()

    private fun waitFor(what: SemanticsMatcher, millis: Long = LONG) =
        compose.waitUntil("${what.description} is on the screen", millis) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

    private fun click(id: Int) {
        waitFor(button(id))
        compose.onNode(button(id)).performScrollTo().performClick()
    }

    /** For what stands beside the map or in a dialog and cannot scroll. */
    private fun press(id: Int) {
        waitFor(button(id))
        compose.onNode(button(id)).performClick()
    }

    private fun menu(id: Int) {
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        click(id)
        compose.waitForIdle()
    }

    private val map get() = compose.onNodeWithContentDescription(text(R.string.world_map))

    private fun waitForTheMap(game: GameModel, millis: Long = LONG) {
        waitFor(hasContentDescription(text(R.string.world_map)), millis)
        compose.waitUntil(LONG) { game.session!!.latest.get() != null }
        compose.waitForIdle()
        Thread.sleep(500) // the map learns of its world with the next frame
        compose.waitForIdle()
    }

    /** Through the map's action for screen readers, because a tap opens the only animal on the tile instead of the tile. */
    @OptIn(ExperimentalTestApi::class)
    private fun inspectTheMiddle(title: String) {
        map.performCustomAccessibilityActionWithLabel(text(R.string.world_what_is_here))
        closeInspectorOf(title)
    }

    private fun closeInspectorOf(title: String) {
        compose.waitUntil("the inspector opens", LONG) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(INSPECTOR_LIST).assertIsDisplayed()
        press(R.string.inspector_close)
        compose.waitForIdle()
    }

    /** Follows somebody from the list of people, opens them there, and lets them go again. */
    private fun followSomebody(game: GameModel, session: ThreadedSimSession) {
        val (id, name) = session.read { it.humans.id[0] to it.humans.name[0]!! }
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        // The tool is called People too, and stands before the menu
        compose.onAllNodes(button(R.string.world_menu_people)).apply {
            get(fetchSemanticsNodes().lastIndex).performScrollTo().performClick()
        }
        waitFor(hasText(text(R.string.people_search)))
        compose.onNodeWithText(text(R.string.people_search)).fill(name)
        val star = hasContentDescription(text(R.string.people_follow, name))
        waitFor(star)
        compose.onNode(star).performClick()
        waitFor(hasContentDescription(text(R.string.people_unfollow, name)))
        compose.onNode(hasText(name) and hasClickAction() and !hasSetTextAction()).performClick()
        waitForTheMap(game)
        waitFor(hasContentDescription(text(R.string.world_following_label, name)))
        assertEquals(listOf(id), session.read { it.pins.toList() })
        closeInspectorOf(name)
        compose.onNodeWithContentDescription(text(R.string.world_following_label, name)).performClick()
    }

    @Test
    fun step1_aWorldIsMadeRunInspectedEditedAndSaved() {
        worlds.deleteRecursively()
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val game = app.game()
            val session = game.session!!

            // New world
            click(R.string.home_new_world)
            waitFor(hasText(text(R.string.newworld_name)))
            compose.waitForPreview()
            compose.onNodeWithText(text(R.string.newworld_name)).fill(NAME)
            compose.onNodeWithText(text(R.string.newworld_seed)).fill("20260101")
            compose.onNodeWithText("128").performScrollTo().performClick()
            click(R.string.newworld_create)
            waitFor(hasText(text(R.string.newworld_growing)))
            waitForTheMap(game, CREATING)
            assertEquals(128, session.read { it.world.side })
            assertEquals(5 * 365, session.read { it.tick })
            assertTrue(session.read { it.animals.count } > 0)
            assertEquals(session.read { it.animals.count }, session.latest.get()!!.animalCount)
            assertEquals(30, session.latest.get()!!.humanCount)

            // Run
            compose.onNodeWithContentDescription(text(R.string.world_speed_max_label)).performClick()
            compose.waitUntil("a year has passed", LONG) { session.latest.get()!!.tick > 6 * 365 }
            compose.onNodeWithContentDescription(text(R.string.world_speed_pause_label)).performClick()
            compose.waitUntil(LONG) { session.status.value.speed == Speed.PAUSED }

            // People have lived through it together and learned something
            assertTrue(session.read { it.humans.count } > 0)
            assertTrue(session.read { s -> s.settlements.isNotEmpty() && s.firstKnown.any { it >= 0 } })

            // The world and the place survive a rotation
            app.recreate()
            assertSame(game, app.game())
            waitForTheMap(game)

            // Paint land
            press(R.string.world_tool_paint)
            waitFor(hasText(MATERIAL))
            compose.onNodeWithText(MATERIAL).performScrollTo().performClick()
            map.performTouchInput { click(center) }
            compose.waitUntil("the stroke is painted", LONG) { session.read { it.world.material[MIDDLE].toInt() == 7 } }
            assertEquals(0, session.read { it.world.water[MIDDLE].toInt() })

            // Paint water beside it
            click(R.string.world_paint_water)
            click(R.string.laws_new_water)
            press(R.string.world_make)
            compose.waitForIdle()
            val made = session.read { s -> s.world.bodies.maxOf { it.id } }
            map.performTouchInput { click(center + Offset(width / 4f, 0f)) }
            compose.waitUntil("the water is painted", LONG) { session.read { s -> s.world.water.any { it.toInt() and 0xFF == made } } }

            // Erase the plants around the middle and plant grass there. One stroke is one step to undo
            click(R.string.world_paint_plants)
            waitFor(hasText(GRASS))
            compose.onNodeWithText(GRASS).performScrollTo().performClick()
            map.performTouchInput { click(center) }
            compose.waitUntil("the grass is planted", LONG) { session.read { it.grassInTheMiddle() } == 50 }
            click(R.string.world_erase_plants)
            map.performTouchInput { click(center) }
            compose.waitUntil("the plants are erased", LONG) { session.read { it.grassInTheMiddle() } == 0 }
            click(R.string.world_undo)
            compose.waitUntil("the plants are back", LONG) { session.read { it.grassInTheMiddle() } == 50 }

            // Place goats
            press(R.string.world_tool_life)
            waitFor(hasText(GOAT))
            compose.onNodeWithText(GOAT).performScrollTo().performClick()
            val animals = session.read { it.animals.count }
            map.performTouchInput { click(center) }
            compose.waitUntil("the goats are placed", LONG) { session.read { it.animals.count } == animals + 10 }
            click(R.string.world_done)
            compose.waitForIdle()

            // Inspect
            inspectTheMiddle(MATERIAL)

            // The air
            menu(R.string.laws_title)
            waitFor(hasText(text(R.string.laws_oxygen), substring = true))
            compose.onNodeWithTag(AirValue.OXYGEN.name).performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
            compose.waitUntil("the oxygen is lower", LONG) { session.read { it.world.airBase.oxygen == 4f } }
            compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
            waitForTheMap(game)

            // The camera leaves the middle for good
            followSomebody(game, session)

            // Save by hand
            menu(R.string.world_menu_save)
            waitFor(hasText(text(R.string.world_saved)))
            compose.onNodeWithText(text(R.string.home_ok)).performClick()
            assertEquals(1, worlds.list().orEmpty().count { it.startsWith("w-") && it.endsWith(".ppw") })

            // Go on without saving, and leave as the system would. Only leaving can save this
            val saved = session.read { it.tick }
            compose.onNodeWithContentDescription(text(R.string.world_speed_month_label)).performClick()
            compose.waitUntil("a month has passed", LONG) { session.latest.get()!!.tick > saved + 30 }
            compose.onNodeWithContentDescription(text(R.string.world_speed_pause_label)).performClick()
            compose.waitUntil(LONG) { session.status.value.speed == Speed.PAUSED }
            note.writeText("${Process.myPid()} ${session.read { "${it.tick} ${stateHash(it)}" }}")
            app.moveToState(Lifecycle.State.CREATED)
        }
    }

    @Test
    fun step2_itContinuesAfterTheProcessWasKilled() {
        val (process, tick, hash) = note.readText().split(" ")
        note.delete()
        assertNotEquals(process, "${Process.myPid()}")
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            val game = app.game()
            val session = game.session!!
            waitFor(hasText(text(R.string.home_continue)))
            compose.onNodeWithText(text(R.string.home_continue_world, NAME, yearOf(tick.toInt()))).assertIsDisplayed().performClick()
            waitForTheMap(game)

            assertEquals("$tick $hash", session.read { "${it.tick} ${stateHash(it)}" })
            inspectTheMiddle(MATERIAL)

            compose.onNodeWithContentDescription(text(R.string.world_speed_month_label)).performClick()
            compose.waitUntil("time goes on", LONG) { session.latest.get()!!.tick > tick.toInt() }

            menu(R.string.world_menu_home)
            waitFor(hasText(text(R.string.home_new_world)))
            assertTrue(worlds.list().orEmpty().isNotEmpty())
        }
        worlds.deleteRecursively()
    }

    private companion object {
        const val NAME = "Story"
        const val MATERIAL = "Granite"
        const val MIDDLE: TileIndex = 64 * 128 + 64
        const val GRASS = "Meadow grass"
        const val GOAT = "Wild goat"
        const val LONG = 60_000L

        /** Five years of nature on a slow emulator. */
        const val CREATING = 300_000L
    }
}
