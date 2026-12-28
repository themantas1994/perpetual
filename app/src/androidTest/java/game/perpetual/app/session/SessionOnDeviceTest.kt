package game.perpetual.app.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.logging.AppLog
import game.perpetual.app.logging.LogFile
import game.perpetual.app.settings.DataStoreSettings
import game.perpetual.app.settings.Theme
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** What only Android can show: its thermal calls, its file system and DataStore on it. */
@RunWith(AndroidJUnit4::class)
class SessionOnDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.cacheDir, "session-test")

    @After
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun itRunsSavesAndLoadsOnThePhone() = runBlocking {
        val log = AppLog(LogFile(File(folder, "log.txt")))
        val sensor = AndroidHeatSensor(context)
        sensor.headroom() // NaN on an emulator; it must not throw
        val session = ThreadedSimSession(
            factory = { state, _, _, _ -> SpeedGate.simulation(state) },
            folder = File(folder, "worlds"),
            tree = fixtureTree,
            settings = FakeSettings(),
            heat = sensor,
            log = log,
        )
        session.start(makeState())
        session.setSpeed(Speed.MAX)
        withTimeout(30_000) { while (session.query { s, _ -> s.tick } < 10) delay(10) }

        session.stop()
        assertTrue(File(folder, "worlds/auto.ppw").length() > 0)
        assertTrue(session.save("one") is SaveOutcome.Done)
        assertTrue(session.save("one") is SaveOutcome.Done)
        assertTrue(File(folder, "worlds/one.bak").isFile)
        assertTrue(session.load("one") is SaveOutcome.Done)
        assertEquals(listOf("auto", "auto-1", "one"), session.slots().map { it.slot }.sorted())
        session.close()
    }

    @Test
    fun settingsAreKeptInAFile() = runBlocking {
        val job = Job()
        val file = File(folder, "settings.preferences_pb")
        DataStoreSettings.open(file, CoroutineScope(Dispatchers.IO + job)).update { it.copy(theme = Theme.DARK) }
        job.cancelAndJoin()

        val again = Job()
        assertEquals(Theme.DARK, DataStoreSettings.open(file, CoroutineScope(Dispatchers.IO + again)).current.value.theme)
        again.cancelAndJoin()
    }
}
