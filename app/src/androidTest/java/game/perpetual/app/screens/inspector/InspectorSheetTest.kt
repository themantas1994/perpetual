package game.perpetual.app.screens.inspector

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Ref
import game.perpetual.core.inspect.describe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InspectorSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val session = FakeSession()
    private var closed = 0

    private fun show() = compose.setContent { MaterialTheme { InspectorSheet(session) { closed++ } } }

    private fun assertRow(name: String, value: String) {
        compose.onNode(hasTestTag(INSPECTOR_LIST)).performScrollToNode(hasText(name) and hasText(value))
        compose.onNode(hasText(name) and hasText(value)).assertIsDisplayed()
    }

    @Test
    fun aLandTileShowsItsMaterialDepositsMoistureAndSite() {
        session.state.world.materials[0].deposits[Deposit.COPPER.ordinal] = 7f
        session.state.world.mined[0] = 50
        session.state.world.moisture[0] = 60
        session.inspect.value = describe(session.state, Ref.Tile(0))
        show()

        assertRow("Material", "Loam")
        assertRow("Hardness", "2 / 10")
        assertRow("Copper", "3.5 / 10")
        assertRow("Moisture", "60 / 100")
        assertRow("Building", "None")
    }

    @Test
    fun atTwiceTheTextSizeALongValueLeavesItsLabelWhole() {
        val name = "Red ironstone with a very long name that the player gave it"
        session.state.world.materials[0].name = name
        session.inspect.value = describe(session.state, Ref.Tile(0))
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                MaterialTheme { Box(Modifier.width(320.dp)) { InspectorSheet(session) {} } }
            }
        }
        val inList = hasAnyAncestor(hasTestTag(INSPECTOR_LIST))
        val label = compose.onNode(hasText("Material") and inList, useUnmergedTree = true)
        val value = compose.onNode(hasText(name) and inList, useUnmergedTree = true)

        // One line of 14 sp at twice the size is 40 dp high; a squeezed label breaks into several
        label.assertIsDisplayed().assertWidthIsAtLeast(80.dp)
        val labelBounds = label.getUnclippedBoundsInRoot()
        assertTrue("label is $labelBounds", labelBounds.bottom - labelBounds.top < 60.dp)
        value.assertIsDisplayed()
        assertTrue("the value has its own line", value.getUnclippedBoundsInRoot().top >= labelBounds.bottom)
    }

    @Test
    fun aViewThatCouldNotBeReadSaysSo() {
        session.inspect.value = InspectView(Ref.Tile(0), "", listOf("inspect_error" to emptyList()), gone = false)
        show()

        compose.onNodeWithText("Could not read this").assertIsDisplayed()
    }

    @Test
    fun somethingThatIsNotThereIsGone() {
        session.inspect.value = describe(session.state, Ref.Animal(1))
        show()

        compose.onNodeWithText("Gone").assertIsDisplayed()
    }

    @Test
    fun closingTakesTheSelectionAway() {
        session.inspect.value = describe(session.state, Ref.Tile(0))
        show()

        compose.onNodeWithText("Close").performClick()

        assertEquals(1, closed)
        assertEquals(listOf("select null"), session.calls)
    }

    @Test
    fun nothingIsShownWithoutASelection() {
        show()

        compose.onNodeWithText("Close").assertDoesNotExist()
    }
}
