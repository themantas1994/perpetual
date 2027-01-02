package game.perpetual.app.screens

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import game.perpetual.app.R

typealias ScreenRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

fun text(id: Int, vararg args: Any): String = ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

/** A button, chip or row with this text, and not a heading that reads the same. */
fun button(id: Int) = hasText(text(id)) and hasClickAction()

/** Moves the slider with this tag, as a finger would. */
fun ScreenRule.slide(tag: String, value: Float): SemanticsNodeInteraction =
    onNodeWithTag(tag).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

/**
 * Replaces what is in a text field. Not `performTextReplacement`, which gives the field the focus and so brings up the keyboard. That
 * comes at its own pace, which Compose's waiting does not see, and on Android 10 it then shrinks the window or dialog: the button that
 * the test has just scrolled to is out of sight when the tap arrives, and the tap does nothing.
 */
fun SemanticsNodeInteraction.fill(text: String): SemanticsNodeInteraction =
    performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }

fun ScreenRule.back() {
    // The screen turns its back handler on only when it has recomposed
    waitForIdle()
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}

private const val PREVIEW_WAIT_MS = 30_000L

/** Waits for the New World screen's preview. It starts after a delay that the test's own waiting does not see. */
fun ComposeTestRule.waitForPreview() = waitUntil("the preview is drawn", PREVIEW_WAIT_MS) {
    onAllNodesWithContentDescription(text(R.string.newworld_preview)).fetchSemanticsNodes().isNotEmpty()
}

/** Answers every system picker with [answer], and keeps what was asked for. */
class FakePicker(private val answer: Any?) : ActivityResultRegistryOwner {
    val asked = ArrayList<Any?>()

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked += input
            @Suppress("UNCHECKED_CAST")
            dispatchResult(requestCode, answer as O)
        }
    }

    @Composable
    fun Around(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides this, content = content)
    }
}
