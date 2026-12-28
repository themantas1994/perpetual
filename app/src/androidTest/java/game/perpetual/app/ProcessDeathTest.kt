package game.perpetual.app

import android.content.Context
import android.os.Process
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Shows that a test can go on after the app's process was killed, as T-UI-1 has to.
 *
 * A test lives in the app's process, so it cannot survive the kill itself. The orchestrator runs every test in a process of its own
 * and Android kills that process when the test ends. The app's files stay. So a story that includes a kill is one class with two
 * tests, in name order: the first plays up to the kill, the second goes on from what was saved. Such a class cleans up its files,
 * because the tests after it see them too.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ProcessDeathTest {
    private val note = File(ApplicationProvider.getApplicationContext<Context>().filesDir, "process-death-test")

    @Test
    fun step1_theAppSavesAndItsProcessDies() {
        ActivityScenario.launch(MainActivity::class.java).use {
            it.moveToState(Lifecycle.State.CREATED) // onStop, where the app will save
            note.writeText("${Process.myPid()}")
        }
        inMemory = "lost when the process dies"
    }

    @Test
    fun step2_aNewProcessFindsWhatWasSaved() {
        val before = note.readText()
        note.delete()
        assertEquals("", inMemory)
        assertNotEquals(before, "${Process.myPid()}")
        ActivityScenario.launch(MainActivity::class.java).use { assertEquals(Lifecycle.State.RESUMED, it.state) }
    }

    private companion object {
        var inMemory = ""
    }
}
