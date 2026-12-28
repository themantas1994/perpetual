package game.perpetual.app.settings

import kotlinx.coroutines.flow.StateFlow

enum class Palette { DEFAULT, COLOUR_BLIND_SAFE }

enum class Theme { SYSTEM, LIGHT, DARK }

/** The player's options (spec 11.3). For [reduceMotion] null follows the system. */
data class Settings(
    val autosaveMinutes: Int = 5,
    val heatLimits: Boolean = true,
    val frameCap: Int = 60,
    val keepScreenOn: Boolean = true,
    val palette: Palette = Palette.DEFAULT,
    val theme: Theme = Theme.SYSTEM,
    val reduceMotion: Boolean? = null,
    val newsLine: Boolean = true,
    val pauseOnDiscovery: Boolean = false,
    val pauseOnPerpetualDeath: Boolean = true,
    val pauseOnLastDeath: Boolean = true,
    val confirmEndLife: Boolean = true,
    val tutorialDone: Boolean = false,
    val tileEditing: Boolean = false,
)

interface SettingsStore {
    val current: StateFlow<Settings>

    suspend fun update(change: (Settings) -> Settings)
}
