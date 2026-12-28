package game.perpetual.app.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** The settings of spec 11.3. */
class DataStoreSettingsTest {
    @TempDir
    lateinit var dir: File

    private val file by lazy { File(dir, "settings.preferences_pb") }

    /** Opens the file, runs [block] and lets go of it again, as when the app's process ends. */
    private fun open(block: suspend (SettingsStore, suspend (String, Any) -> Unit) -> Unit) = runBlocking {
        val job = Job()
        val data = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val store = DataStoreSettings(data)
        block(store) { key, value ->
            data.edit { if (value is Int) it[intPreferencesKey(key)] = value else it[stringPreferencesKey(key)] = value as String }
        }
        job.cancelAndJoin()
    }

    @Test
    fun `a new install has the defaults`() = open { store, _ -> assertEquals(Settings(), store.current.value) }

    @Test
    fun `every setting is kept`() {
        val changed = Settings(
            autosaveMinutes = 15,
            heatLimits = false,
            frameCap = 30,
            keepScreenOn = false,
            palette = Palette.COLOUR_BLIND_SAFE,
            theme = Theme.DARK,
            reduceMotion = false,
            newsLine = false,
            pauseOnDiscovery = true,
            pauseOnPerpetualDeath = false,
            pauseOnLastDeath = false,
            confirmEndLife = false,
            tutorialDone = true,
            tileEditing = true,
        )
        open { store, _ ->
            store.update { changed }
            assertEquals(changed, store.current.value)
        }
        open { store, _ ->
            assertEquals(changed, store.current.value, "after the app started again")
            store.update { it.copy(reduceMotion = null) }
        }
        open { store, _ -> assertEquals(changed.copy(reduceMotion = null), store.current.value) }
    }

    @Test
    fun `updates build on each other`() = open { store, _ ->
        store.update { it.copy(autosaveMinutes = 0) }
        store.update { it.copy(theme = Theme.LIGHT) }

        assertEquals(Settings(autosaveMinutes = 0, theme = Theme.LIGHT), store.current.value)
    }

    @Test
    fun `a value outside its range is the default`() {
        open { store, _ ->
            store.update { it.copy(autosaveMinutes = 7, frameCap = 120) }
            assertEquals(Settings(), store.current.value)
        }
        open { _, put ->
            put("autosaveMinutes", -1)
            put("palette", "NEON")
        }
        open { store, _ -> assertEquals(Settings(), store.current.value) }
    }

    @Test
    fun `a broken file gives the defaults and can be written again`() {
        file.writeText("this is not a preferences file")
        open { _, _ -> }
        val job = Job()
        runBlocking {
            val store = DataStoreSettings.open(file, CoroutineScope(Dispatchers.IO + job))
            assertEquals(Settings(), store.current.value)
            store.update { it.copy(tileEditing = true) }
            assertEquals(true, store.current.value.tileEditing)
            job.cancelAndJoin()
        }
    }
}
