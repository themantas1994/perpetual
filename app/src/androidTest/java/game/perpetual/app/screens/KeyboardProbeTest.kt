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

    private fun tries(settle: Long): String {
        val lines = ArrayList<String>()
        var missed = 0
        repeat(12) { i ->
            session.sent.clear()
            compose.onNode(button(R.string.laws_new_material)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Ash")
            if (settle > 0) {
                SystemClock.sleep(settle)
                compose.waitForIdle()
            }
            compose.onNode(button(R.string.laws_apply)).performScrollTo()
            val before = place()
            compose.onNode(button(R.string.laws_apply)).performClick()
            compose.waitForIdle()
            if (session.sent.isEmpty()) {
                missed++
                val after = place()
                SystemClock.sleep(1000)
                compose.waitForIdle()
                if (lines.size < 3) lines += "try $i: $before, then $after, a second later ${place()}"
                compose.onNode(button(R.string.home_cancel)).performScrollTo().performClick()
                compose.waitForIdle()
            }
            SystemClock.sleep(300)
        }
        return "missed $missed of 12 after $settle ms\n" + lines.joinToString("\n")
    }

    @Test
    fun a_asItIs() {
        compose.setContent { Sheet() }
        fail(tries(0))
    }

    @Test
    fun b_settled() {
        compose.setContent { Sheet() }
        fail(tries(1500))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun c_withoutKeyboard() {
        compose.setContent { InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) { Sheet() } }
        fail(tries(0))
    }

    @Test
    fun d_howTheScreenChanges() {
        compose.setContent { Sheet() }
        compose.onNode(button(R.string.laws_new_material)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.laws_name)).performTextReplacement("Ash")
        val seen = ArrayList<String>()
        val start = SystemClock.uptimeMillis()
        compose.onNode(button(R.string.laws_apply)).performScrollTo()
        while (SystemClock.uptimeMillis() - start < 4000) {
            val r = Rect()
            compose.activity.window.decorView.getWindowVisibleDisplayFrame(r)
            val now = "${place()}, visible ${r.bottom}"
            if (seen.lastOrNull()?.substringAfter("ms: ") != now) seen += "${SystemClock.uptimeMillis() - start} ms: $now"
        }
        fail(seen.take(11).joinToString("\n"))
    }
}
