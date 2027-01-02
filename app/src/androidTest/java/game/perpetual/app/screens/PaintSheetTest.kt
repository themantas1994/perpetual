package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.laws.LawsData
import game.perpetual.app.screens.laws.draftOf
import game.perpetual.app.screens.world.paint.PaintSheet
import game.perpetual.app.screens.world.paint.PaintState
import game.perpetual.app.screens.world.paint.PaintTab
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaintSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession()
    private val state = PaintState()
    private val done = ArrayList<String>()
    private val data = makeState().let { s ->
        val grass = PlantSpecies(0, "Meadow grass", -1, 0.25f, 0f, 3f, 1f, 0f, Habitat.LAND, FloatArray(5))
        LawsData(s.world.airBase, s.world.air, s.world.materials.map { draftOf(it) }, emptyList(), listOf(draftOf(grass)), emptyList())
    }

    private fun show() = compose.setContent {
        PaintSheet(CommandSender(session), state, data, PaintTab.entries.toSet(), { done += "done" })
    }

    @Test
    fun landCanBeChosenAndMade() {
        session.result = CommandResult.Ok(7)
        show()
        compose.onNodeWithText("Loam").performClick()
        compose.slide(text(R.string.world_brush), 3f)
        compose.onNode(button(R.string.laws_new_material)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.laws_name)).fill("Ash")
        compose.onNode(button(R.string.laws_apply)).performScrollTo().performClick()
        compose.onNode(button(R.string.world_done)).performScrollTo().performClick()
        assertEquals("Ash", (session.sent.single() as Command.DefineMaterial).material.name)
        assertEquals(listOf(7, 3), listOf(state.material, state.brush))
        assertEquals(listOf("done"), done)
    }

    @Test
    fun waterCanBeChosenAndMade() {
        session.result = CommandResult.Ok(4)
        show()
        compose.onNode(button(R.string.world_paint_water)).performClick()
        compose.onNode(button(R.string.world_remove_water)).performClick()
        assertEquals(0, state.body)
        compose.onNode(button(R.string.laws_new_water)).performScrollTo().performClick()
        compose.onNode(button(R.string.laws_flow_sea)).performClick()
        compose.onNode(button(R.string.world_make)).performClick()
        val made = (session.sent.single() as Command.CreateWater).body
        assertEquals(WaterKind.SEA to 8f, made.kind to made.salt)
        assertEquals(4, state.body)
    }

    @Test
    fun newWaterCanBeGivenUp() {
        show()
        compose.onNode(button(R.string.world_paint_water)).performClick()
        compose.onNode(button(R.string.laws_new_water)).performScrollTo().performClick()
        compose.onNode(button(R.string.home_cancel)).performClick()
        compose.onNodeWithText(text(R.string.world_make)).assertDoesNotExist()
        assertEquals(emptyList<Command>(), session.sent)
    }

    @Test
    fun plantsCanBeChosenOrErased() {
        show()
        compose.onNode(button(R.string.world_paint_plants)).performClick()
        compose.onNodeWithText("Meadow grass").performScrollTo().performClick()
        compose.slide(text(R.string.world_plant_amount), 70f)
        compose.waitForIdle()
        assertEquals(0 to 70, state.plant to state.amount)
        compose.onNode(button(R.string.world_erase_plants)).performScrollTo().performClick()
        assertEquals(true, state.erase)
        compose.onNode(button(R.string.world_undo)).performScrollTo().performClick()
        assertEquals(listOf<Command>(Command.UndoPaint), session.sent)
    }
}
