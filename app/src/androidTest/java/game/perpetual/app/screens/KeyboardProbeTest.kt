package game.perpetual.app.screens

import android.graphics.Rect
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.laws.LawsData
import game.perpetual.app.screens.laws.draftOf
import game.perpetual.app.screens.world.paint.PaintSheet
import game.perpetual.app.screens.world.paint.PaintState
import game.perpetual.app.screens.world.paint.PaintTab
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyboardProbeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession().apply { result = CommandResult.Ok(7) }
    private val data = makeState().let { s ->
        LawsData(s.world.airBase, s.world.air, s.world.materials.map { draftOf(it) }, emptyList(), emptyList(), emptyList())
    }

    @Composable
    private fun Sheet() = PaintSheet(CommandSender(session), PaintState(), data, PaintTab.entries.toSet(), {})

    private fun place(): String {
        val node = compose.onNode(button(R.string.laws_apply)).fetchSemanticsNode()
        return "apply ${node.boundsInRoot.top.toInt()}-${node.boundsInRoot.bottom.toInt()} of ${node.root?.semanticsOwner?.rootSemanticsNode?.size?.height}"
    }

    private fun watch(): String {
        compose.onNode(button(R.string.laws_new_material)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Ash")
        val seen = ArrayList<String>()
        val start = SystemClock.uptimeMillis()
        compose.onNode(button(R.string.laws_apply)).performScrollTo()
        while (SystemClock.uptimeMillis() - start < 4000) {
            val now = place()
            if (seen.lastOrNull()?.substringAfter("ms: ") != now) seen += "${SystemClock.uptimeMillis() - start} ms: $now"
        }
        compose.onNode(button(R.string.laws_apply)).performClick()
        compose.waitForIdle()
        return (seen + "sent ${session.sent.size}").takeLast(11).joinToString("\n")
    }

    @Test
    fun a_withKeyboardTheTapComesLate() {
        compose.setContent { Sheet() }
        fail(watch())
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun b_withoutKeyboardTheTapComesLate() {
        compose.setContent { InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) { Sheet() } }
        fail(watch())
    }

    @Test
    fun c_windowWithoutKeyboard() {
        compose.runOnUiThread { compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM) }
        compose.setContent { androidx.compose.material3.OutlinedTextField("a", {}, label = { androidx.compose.material3.Text("field") }) }
        compose.onNodeWithText("field").performClick()
        SystemClock.sleep(3000)
        val r = Rect()
        compose.activity.window.decorView.getWindowVisibleDisplayFrame(r)
        fail("visible to ${r.bottom} of ${compose.activity.window.decorView.height}")
    }
}
