package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.laws.AirValue
import game.perpetual.app.screens.laws.LawTab
import game.perpetual.app.screens.laws.WorldLawsScreen
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorldLawsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession().apply { state.world.bodies += WaterBody(1, "Ona River", WaterKind.RIVER, 0f, 0f, 1f, 5f) }
    private var left = false

    private fun show() = compose.setContent { WorldLawsScreen(session, { left = true }) }

    private fun tab(id: Int) = compose.onNode(button(id)).performClick()

    private fun apply() = compose.onNode(button(R.string.laws_apply)).performScrollTo().performClick()

    @Test
    fun eachAirSliderSendsItsOwnValue() {
        show()
        val line = text(R.string.laws_air_line, text(R.string.laws_oxygen), 7f, text(R.string.laws_note_fire))
        compose.onNodeWithText(line).assertIsDisplayed()
        for (which in AirValue.entries) compose.slide(which.name, 2f)
        compose.waitForIdle()
        val patches = session.sent.map { (it as Command.SetAir).patch }
        assertEquals(AirValue.entries.size, patches.size)
        assertEquals(listOf(2f, null), listOf(patches[0].oxygen, patches[0].rain))
        assertEquals(2f, patches[4].rain)
    }

    @Test
    fun waterIsEditedAndMade() {
        show()
        tab(R.string.laws_tab_water)
        compose.onNodeWithText("Ona River").performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Far River")
        compose.onNode(button(R.string.laws_flow_lake)).performClick()
        compose.slide(text(R.string.laws_salt), 2f)
        compose.slide(text(R.string.laws_poison), 1f)
        compose.slide(text(R.string.laws_acid), 3f)
        compose.slide(text(R.string.laws_nourishment), 9f)
        apply()
        val body = (session.sent.single() as Command.EditWater).body
        assertEquals(listOf("Far River", WaterKind.LAKE), listOf(body.name, body.kind))
        assertEquals(listOf(2f, 1f, 3f, 9f), listOf(body.salt, body.poison, body.acid, body.nourishment))
        compose.onNodeWithText(text(R.string.laws_new_water_of, text(R.string.laws_flow_sea))).performScrollTo().performClick()
        assertEquals(-1, (session.sent.last() as Command.CreateWater).body.id)
    }

    @Test
    fun aMaterialIsEdited() {
        show()
        tab(R.string.laws_tab_land)
        compose.onNodeWithText("Loam").performClick()
        compose.onNodeWithText(text(R.string.laws_colour)).performTextReplacement("#102030")
        for (id in listOf(R.string.laws_hardness, R.string.laws_edge, R.string.laws_fertility, R.string.laws_poison, R.string.laws_fuel)) {
            compose.slide(text(id), 4f)
        }
        compose.slide(text(R.string.newworld_deposit_tin), 6f)
        apply()
        val material = (session.sent.single() as Command.DefineMaterial).material
        assertEquals(0xFF102030.toInt(), material.colour)
        assertEquals(listOf(4f, 4f, 4f, 4f, 4f), material.run { listOf(hardness, edge, fertility, poison, fuel) })
        assertEquals(6f, material.deposits[1])
    }

    @Test
    fun aRefusalShowsItsReasonAndKeepsTheEditor() {
        session.result = CommandResult.Refused(Refusal.NAME_EMPTY)
        show()
        tab(R.string.laws_tab_land)
        compose.onNode(button(R.string.laws_new_material)).performClick()
        apply()
        compose.onNodeWithText(text(R.string.world_refused_name_empty)).performScrollTo().assertIsDisplayed()
        compose.onNode(button(R.string.home_cancel)).performScrollTo().performClick()
        compose.onNodeWithText("Loam").assertIsDisplayed()
    }

    @Test
    fun aPlantIsMade() {
        show()
        tab(R.string.laws_tab_plants)
        compose.onNode(button(R.string.laws_new_plant)).performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Fern")
        compose.slide(text(R.string.laws_growth), 0.5f)
        for (id in listOf(R.string.laws_woody, R.string.laws_fibre, R.string.laws_edible, R.string.laws_sap)) compose.slide(text(id), 2f)
        compose.onNode(button(R.string.laws_habitat_shore)).performScrollTo().performClick()
        compose.slide(text(R.string.laws_salt_max), 8f)
        apply()
        val plant = (session.sent.single() as Command.DefinePlant).species
        assertEquals(listOf("Fern", 0.5f, 8f), listOf(plant.name, plant.growth, plant.tolerance[4]))
    }

    @Test
    fun anAnimalIsMade() {
        show()
        tab(R.string.laws_tab_animals)
        compose.onNode(button(R.string.laws_new_animal)).performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Elk")
        for (id in listOf(R.string.laws_size, R.string.laws_temper, R.string.laws_speed, R.string.laws_litter)) compose.slide(text(id), 3f)
        compose.slide(text(R.string.laws_gestation), 200f)
        compose.slide(text(R.string.laws_mature), 500f)
        compose.slide(text(R.string.laws_lifespan), 14f)
        compose.onNode(button(R.string.laws_flies)).performScrollTo().performClick()
        compose.slide(text(R.string.laws_cap_share), 0.1f)
        apply()
        val animal = (session.sent.single() as Command.DefineAnimal).species
        assertEquals(listOf(200, 500, 14 * 365), listOf(animal.gestationDays, animal.matureDays, animal.lifespanDays))
        assertEquals(true, animal.flies)
    }

    private fun seedSpecies() {
        session.state.plantSpecies += PlantSpecies(0, "Meadow grass", -1, 0.25f, 0f, 3f, 1f, 0f, Habitat.LAND, FloatArray(5))
        session.state.animalSpecies += AnimalSpecies(
            0, "Deer", -1, intArrayOf(), intArrayOf(), 5f, 5f, 6, 1, 200, 500, 14 * 365, Habitat.LAND, false, 0.12f, FloatArray(5),
        )
    }

    @Test
    fun theDietOfANewAnimalIsChosen() {
        seedSpecies()
        show()
        tab(R.string.laws_tab_animals)
        compose.onNode(button(R.string.laws_new_animal)).performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Lynx")
        compose.onNodeWithText("Meadow grass").performScrollTo().performClick()
        compose.onNodeWithText("Deer").performScrollTo().performClick()
        apply()
        val animal = (session.sent.single() as Command.DefineAnimal).species
        assertEquals(listOf(0), animal.eatsPlants.toList())
        assertEquals(listOf(0), animal.eatsAnimals.toList())
    }

    @Test
    fun anExistingPlantAndAnimalAreEdited() {
        seedSpecies()
        show()
        tab(R.string.laws_tab_plants)
        compose.onNodeWithText("Meadow grass").performClick()
        compose.slide(text(R.string.laws_woody), 4f)
        apply()
        val plant = (session.sent.single() as Command.DefinePlant).species
        assertEquals(listOf(0, "Meadow grass", 4f), listOf(plant.id, plant.name, plant.woody))
        tab(R.string.laws_tab_animals)
        compose.onNodeWithText("Deer").performClick()
        compose.slide(text(R.string.laws_size), 6f)
        apply()
        val animal = (session.sent.last() as Command.DefineAnimal).species
        assertEquals(listOf(0, "Deer", 6f), listOf(animal.id, animal.name, animal.size))
    }

    @Test
    fun backLeavesTheEditorAndThenTheScreen() {
        show()
        tab(R.string.laws_tab_land)
        compose.onNodeWithText("Loam").performClick()
        compose.back()
        assertEquals(false, left)
        compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
        assertEquals(true, left)
    }

    @Test
    fun tabsWithNothingBehindThemAreLeftOut() {
        compose.setContent { WorldLawsScreen(session, {}, tabs = setOf(LawTab.AIR)) }
        compose.onNodeWithText(text(R.string.laws_tab_plants)).assertDoesNotExist()
    }
}
