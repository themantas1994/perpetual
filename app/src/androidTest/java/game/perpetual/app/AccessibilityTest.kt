package game.perpetual.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.back
import game.perpetual.app.screens.button
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.screens.text
import game.perpetual.app.session.SaveSlot
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T-UI-2: every control is labelled and at least 48 dp. This stands in for Google's Accessibility Scanner on those two checks only:
 * it does not look at contrast or at the space between controls. The second run has text at 200% and a right-to-left layout
 * (spec 10.11, 10.13).
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession().apply {
        saved = listOf(SaveSlot("w-a", SaveHeader("Ireka", 0, 7, 128, 0, "0.1.0", 1, 0)))
        latest.set(Snapshot(16))
    }
    private val maker = object : WorldMaker {
        override suspend fun preview(spec: WorldSpec): SimState = makeState()

        override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState = makeState()
    }

    @Composable
    private fun Screens() = AppScreens(session, FakeSettings(), maker, newProcess = { false }, errorReport = {})

    private val faults = ArrayList<String>()

    private fun check(screen: String) {
        compose.waitForIdle()
        val least = 48 * compose.activity.resources.displayMetrics.density - 1
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        for (node in nodes) {
            val name = name(node)
            if (name.isBlank()) faults += "$screen: a control without a label at ${node.boundsInRoot}"
            // One that is partly scrolled away is not measured
            val whole = node.boundsInRoot.width >= node.size.width - 1 && node.boundsInRoot.height >= node.size.height - 1
            // The size as laid out. Not the touch bounds, which Compose pads to 48 dp for anything that takes a click, and not the
            // node's size, which for a Material chip is the 32 dp that is drawn inside the 48 dp that it takes
            val width = node.layoutInfo.width
            val height = node.layoutInfo.height
            if (whole && (width < least || height < least)) faults += "$screen: '$name' is $width x $height"
        }
    }

    private fun name(node: SemanticsNode): String {
        val config = node.config
        val said = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)
        return said.joinToString(" ").trim()
    }

    /** Without this the check could pass by measuring the touch area, which Compose pads to 48 dp for anything that takes a click. */
    @Test
    fun aControlUnder48DpIsReported() {
        compose.setContent {
            Box(Modifier.size(8.dp).clickable {}.semantics { contentDescription = "small" })
        }
        check("probe")
        assertEquals(1, faults.size)
    }

    private fun click(id: Int) {
        compose.onNode(button(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** For what stands under the map, which does not scroll. */
    private fun press(id: Int) {
        compose.onNode(button(id)).performClick()
        compose.waitForIdle()
    }

    private fun menu(id: Int) {
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        compose.onAllNodes(button(id)).apply { get(fetchSemanticsNodes().lastIndex).performScrollTo().performClick() }
        compose.waitForIdle()
    }

    private fun walk() {
        check("home")
        for (way in listOf(R.string.home_new_world, R.string.home_saved_worlds, R.string.home_settings, R.string.home_help)) {
            click(way)
            check(text(way))
            compose.back()
        }
        click(R.string.home_continue)
        check("world")
        for (tool in listOf(R.string.world_tool_paint, R.string.world_tool_life, R.string.tool_people, R.string.tool_events)) {
            press(tool)
            check(text(tool))
        }
        press(R.string.world_tool_look)
        compose.onNodeWithContentDescription(text(R.string.world_menu)).performClick()
        check("menu")
        compose.back()
        for (entry in listOf(
            R.string.world_menu_chronicle,
            R.string.world_menu_people,
            R.string.perpetuals_title,
            R.string.world_menu_tech_tree,
            R.string.laws_title,
            R.string.world_menu_help,
        )) {
            menu(entry)
            check(text(entry))
            compose.back()
        }
        assertEquals(emptyList<String>(), faults)
    }

    @Test
    fun everyControlIsLabelledAndLargeEnough() {
        compose.setContent { Screens() }
        walk()
    }

    @Test
    fun theSameWithLargeTextFromRightToLeft() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 2f),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) { Screens() }
        }
        walk()
    }
}
