package game.perpetual.app.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.R
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.settings.SettingItem
import game.perpetual.app.screens.settings.SettingsScreen
import game.perpetual.app.settings.Palette
import game.perpetual.app.settings.Settings
import game.perpetual.app.settings.Theme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val store = FakeSettings(Settings(tutorialDone = true))

    private fun tap(id: Int, vararg args: Any) {
        compose.onNodeWithText(text(id, *args)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun everyControlChangesItsSetting() {
        var left = false
        compose.setContent { SettingsScreen(store, { left = true }) }
        tap(R.string.settings_autosave_minutes, 15)
        tap(R.string.settings_heat_limits)
        tap(R.string.settings_frames, 30)
        tap(R.string.settings_keep_screen_on)
        tap(R.string.settings_palette_safe)
        tap(R.string.settings_theme_dark)
        // "As the device" is under Theme and under Motion
        tap(R.string.settings_motion_reduced)
        tap(R.string.settings_news_line)
        tap(R.string.settings_pause_discovery)
        tap(R.string.settings_pause_perpetual_death)
        tap(R.string.settings_pause_last_death)
        tap(R.string.settings_confirm_end_life)
        tap(R.string.settings_tutorial_again)
        tap(R.string.settings_tile_editing)
        assertEquals(
            Settings(
                autosaveMinutes = 15,
                heatLimits = false,
                frameCap = 30,
                keepScreenOn = false,
                palette = Palette.COLOUR_BLIND_SAFE,
                theme = Theme.DARK,
                reduceMotion = true,
                newsLine = false,
                pauseOnDiscovery = true,
                pauseOnPerpetualDeath = false,
                pauseOnLastDeath = false,
                confirmEndLife = false,
                tutorialDone = false,
                tileEditing = true,
            ),
            store.current.value,
        )
        tap(R.string.settings_motion_full)
        assertEquals(false, store.current.value.reduceMotion)
        compose.onAllNodesWithText(text(R.string.settings_follow_system))[1].performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(null, store.current.value.reduceMotion)
        compose.onNodeWithContentDescription(text(R.string.settings_back)).performScrollTo().performClick()
        assertEquals(true, left)
    }

    @Test
    fun settingsThatDoNothingYetAreLeftOut() {
        compose.setContent { SettingsScreen(store, {}, available = SettingItem.entries.toSet() - SettingItem.TILE_EDITING) }
        compose.onNodeWithText(text(R.string.settings_tile_editing)).assertDoesNotExist()
    }
}
