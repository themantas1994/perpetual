package game.perpetual.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

/**
 * [SettingsStore] on DataStore preferences. A value that is missing or outside its range reads as the default.
 *
 * Make one for the whole app: DataStore allows one instance a file. The constructor reads the file and waits for it, so that no
 * screen ever shows the defaults of a player who changed them.
 */
class DataStoreSettings(private val data: DataStore<Preferences>) : SettingsStore {
    private val lock = Mutex()
    private val settings = MutableStateFlow(
        runBlocking {
            read(data.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.first())
        },
    )
    override val current: StateFlow<Settings> = settings.asStateFlow()

    override suspend fun update(change: (Settings) -> Settings) = lock.withLock {
        settings.value = try {
            read(data.edit { write(it, change(read(it))) })
        } catch (e: IOException) {
            // No room to write: the choice still holds until the app ends
            change(settings.value)
        }
    }

    companion object {
        fun open(context: Context): DataStoreSettings = open(context.preferencesDataStoreFile("settings"))

        /** A file that cannot be understood is replaced by an empty one. */
        fun open(file: File, scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)): DataStoreSettings =
            DataStoreSettings(
                PreferenceDataStoreFactory.create(
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                    scope = scope,
                    produceFile = { file },
                ),
            )

        private val AUTOSAVE_MINUTES = intPreferencesKey("autosaveMinutes")
        private val HEAT_LIMITS = booleanPreferencesKey("heatLimits")
        private val FRAME_CAP = intPreferencesKey("frameCap")
        private val KEEP_SCREEN_ON = booleanPreferencesKey("keepScreenOn")
        private val PALETTE = stringPreferencesKey("palette")
        private val THEME = stringPreferencesKey("theme")
        private val REDUCE_MOTION = booleanPreferencesKey("reduceMotion")
        private val NEWS_LINE = booleanPreferencesKey("newsLine")
        private val PAUSE_ON_DISCOVERY = booleanPreferencesKey("pauseOnDiscovery")
        private val PAUSE_ON_PERPETUAL_DEATH = booleanPreferencesKey("pauseOnPerpetualDeath")
        private val PAUSE_ON_LAST_DEATH = booleanPreferencesKey("pauseOnLastDeath")
        private val CONFIRM_END_LIFE = booleanPreferencesKey("confirmEndLife")
        private val TUTORIAL_DONE = booleanPreferencesKey("tutorialDone")
        private val TILE_EDITING = booleanPreferencesKey("tileEditing")

        private val AUTOSAVE_CHOICES = setOf(0, 5, 15)
        private val FRAME_CHOICES = setOf(30, 60)

        private fun read(p: Preferences): Settings {
            val d = Settings()
            return Settings(
                autosaveMinutes = p[AUTOSAVE_MINUTES]?.takeIf { it in AUTOSAVE_CHOICES } ?: d.autosaveMinutes,
                heatLimits = p[HEAT_LIMITS] ?: d.heatLimits,
                frameCap = p[FRAME_CAP]?.takeIf { it in FRAME_CHOICES } ?: d.frameCap,
                keepScreenOn = p[KEEP_SCREEN_ON] ?: d.keepScreenOn,
                palette = Palette.entries.firstOrNull { it.name == p[PALETTE] } ?: d.palette,
                theme = Theme.entries.firstOrNull { it.name == p[THEME] } ?: d.theme,
                reduceMotion = p[REDUCE_MOTION],
                newsLine = p[NEWS_LINE] ?: d.newsLine,
                pauseOnDiscovery = p[PAUSE_ON_DISCOVERY] ?: d.pauseOnDiscovery,
                pauseOnPerpetualDeath = p[PAUSE_ON_PERPETUAL_DEATH] ?: d.pauseOnPerpetualDeath,
                pauseOnLastDeath = p[PAUSE_ON_LAST_DEATH] ?: d.pauseOnLastDeath,
                confirmEndLife = p[CONFIRM_END_LIFE] ?: d.confirmEndLife,
                tutorialDone = p[TUTORIAL_DONE] ?: d.tutorialDone,
                tileEditing = p[TILE_EDITING] ?: d.tileEditing,
            )
        }

        private fun write(p: MutablePreferences, s: Settings) {
            p[AUTOSAVE_MINUTES] = s.autosaveMinutes
            p[HEAT_LIMITS] = s.heatLimits
            p[FRAME_CAP] = s.frameCap
            p[KEEP_SCREEN_ON] = s.keepScreenOn
            p[PALETTE] = s.palette.name
            p[THEME] = s.theme.name
            val reduce = s.reduceMotion
            if (reduce == null) p.remove(REDUCE_MOTION) else p[REDUCE_MOTION] = reduce
            p[NEWS_LINE] = s.newsLine
            p[PAUSE_ON_DISCOVERY] = s.pauseOnDiscovery
            p[PAUSE_ON_PERPETUAL_DEATH] = s.pauseOnPerpetualDeath
            p[PAUSE_ON_LAST_DEATH] = s.pauseOnLastDeath
            p[CONFIRM_END_LIFE] = s.confirmEndLife
            p[TUTORIAL_DONE] = s.tutorialDone
            p[TILE_EDITING] = s.tileEditing
        }
    }
}
