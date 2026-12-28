package game.perpetual.app

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.screens.button
import game.perpetual.app.screens.text
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.world.generateWorld
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Base64

/** The debug file of the debug build (decision 0004), with the real session and what this phone says of itself. */
@RunWith(AndroidJUnit4::class)
class DebugFileOnDeviceTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = File(context.cacheDir, "debug.txt")

    @After
    fun clean() {
        file.delete()
        File(context.filesDir, "worlds").deleteRecursively()
    }

    /** Writes the file and waits until the notice says that [holds] is in it. */
    private fun written(holds: Int): String {
        compose.runOnUiThread { compose.activity.game.writeDebugFile { file.outputStream() } }
        val said = hasText(text(R.string.debug_file_saved, text(holds)))
        compose.waitUntil(30_000) { compose.onAllNodes(said).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(button(R.string.home_ok)).performClick()
        return file.readText()
    }

    @Test
    fun theButtonIsThereAndNoSpeedTestIs() {
        compose.onNode(button(R.string.debug_file)).performScrollTo().assertIsDisplayed()
        compose.onNode(button(R.string.debug_speed_test)).assertDoesNotExist()
    }

    @Test
    fun itIsWrittenWithoutAWorldAndWithOne() {
        val without = written(R.string.debug_file_no_world)
        for (part in listOf("0.1.0 debug", Build.MODEL, "API ${Build.VERSION.SDK_INT}", "No world is open", "Memory class: ")) {
            assertTrue("$part is missing in\n$without", part in without)
        }

        val game = compose.activity.game
        val session = game.session!!
        val tree = game.container.tree!!
        session.start(generateWorld(WorldSpec(1, 128, 0.45f, 2f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), 0, 0), tree))
        val hash = runBlocking { session.query { s, _ -> stateHash(s) } }
        val save = written(
            R.string.debug_file_open_world,
        ).substringAfter("-----BEGIN WORLD SAVE-----\n").substringBefore("-----END WORLD SAVE-----")
        val loaded = SaveCodec.read(Base64.getMimeDecoder().decode(save).inputStream(), tree) as LoadResult.Loaded
        assertEquals(hash, stateHash(loaded.state))
    }
}
