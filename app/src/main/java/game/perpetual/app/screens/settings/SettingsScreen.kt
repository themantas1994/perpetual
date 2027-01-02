package game.perpetual.app.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import game.perpetual.app.R
import game.perpetual.app.settings.Palette
import game.perpetual.app.settings.Settings
import game.perpetual.app.settings.SettingsStore
import game.perpetual.app.settings.Theme
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.LocalPerpetuals
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.SwitchRow
import game.perpetual.app.ui.TouchSize
import kotlinx.coroutines.launch

/** The settings of spec 11.3. One that does nothing yet can be left out. */
enum class SettingItem {
    AUTOSAVE,
    HEAT_LIMITS,
    FRAME_CAP,
    KEEP_SCREEN_ON,
    PALETTE,
    THEME,
    REDUCE_MOTION,
    NEWS_LINE,
    PAUSE_ON_EVENT,
    CONFIRM_END_LIFE,
    TUTORIAL,
    TILE_EDITING,
}

@Composable
fun SettingsScreen(
    store: SettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    available: Set<SettingItem> = SettingItem.entries.toSet(),
) {
    val settings by store.current.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    fun set(change: (Settings) -> Settings) {
        scope.launch { store.update(change) }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.settings_title), onBack)
        for (item in SettingItem.entries.filter { it in available }) {
            when (item) {
                SettingItem.AUTOSAVE -> {
                    Heading(R.string.settings_autosave)
                    Choices(
                        listOf(0, 5, 15),
                        settings.autosaveMinutes,
                        {
                            if (it == 0) {
                                stringResource(R.string.settings_autosave_leaving)
                            } else {
                                stringResource(R.string.settings_autosave_minutes, it)
                            }
                        },
                        { minutes -> set { it.copy(autosaveMinutes = minutes) } },
                    )
                }

                SettingItem.HEAT_LIMITS -> Toggle(R.string.settings_heat_limits, settings.heatLimits) { on ->
                    set { it.copy(heatLimits = on) }
                }

                SettingItem.FRAME_CAP -> {
                    Heading(R.string.settings_frame_cap)
                    Choices(
                        listOf(30, 60),
                        settings.frameCap,
                        { stringResource(R.string.settings_frames, it) },
                        { cap -> set { it.copy(frameCap = cap) } },
                    )
                }

                SettingItem.KEEP_SCREEN_ON -> Toggle(R.string.settings_keep_screen_on, settings.keepScreenOn) { on ->
                    set { it.copy(keepScreenOn = on) }
                }

                SettingItem.PALETTE -> {
                    Heading(R.string.settings_palette)
                    Choices(
                        Palette.entries,
                        settings.palette,
                        {
                            stringResource(
                                if (it == Palette.DEFAULT) R.string.settings_palette_default else R.string.settings_palette_safe,
                            )
                        },
                        { palette -> set { it.copy(palette = palette) } },
                    )
                }

                SettingItem.THEME -> {
                    Heading(R.string.settings_theme)
                    Choices(
                        Theme.entries,
                        settings.theme,
                        {
                            stringResource(
                                when (it) {
                                    Theme.SYSTEM -> R.string.settings_follow_system
                                    Theme.LIGHT -> R.string.settings_theme_light
                                    Theme.DARK -> R.string.settings_theme_dark
                                },
                            )
                        },
                        { theme -> set { it.copy(theme = theme) } },
                    )
                }

                SettingItem.REDUCE_MOTION -> {
                    Heading(R.string.settings_reduce_motion)
                    Choices<Motion>(
                        Motion.entries,
                        Motion.entries.first { it.value == settings.reduceMotion },
                        { stringResource(it.label) },
                        { motion -> set { it.copy(reduceMotion = motion.value) } },
                    )
                }

                SettingItem.NEWS_LINE -> Toggle(R.string.settings_news_line, settings.newsLine) { on ->
                    set { it.copy(newsLine = on) }
                }

                SettingItem.PAUSE_ON_EVENT -> {
                    Heading(R.string.settings_pause_on)
                    Toggle(R.string.settings_pause_discovery, settings.pauseOnDiscovery) { on ->
                        set { it.copy(pauseOnDiscovery = on) }
                    }
                    if (LocalPerpetuals.current) {
                        Toggle(R.string.settings_pause_perpetual_death, settings.pauseOnPerpetualDeath) { on ->
                            set { it.copy(pauseOnPerpetualDeath = on) }
                        }
                    }
                    Toggle(R.string.settings_pause_last_death, settings.pauseOnLastDeath) { on ->
                        set { it.copy(pauseOnLastDeath = on) }
                    }
                }

                SettingItem.CONFIRM_END_LIFE -> Toggle(R.string.settings_confirm_end_life, settings.confirmEndLife) { on ->
                    set { it.copy(confirmEndLife = on) }
                }

                SettingItem.TUTORIAL -> OutlinedButton(
                    { set { it.copy(tutorialDone = false) } },
                    Modifier.heightIn(min = TouchSize),
                    enabled = settings.tutorialDone,
                ) { Text(stringResource(R.string.settings_tutorial_again)) }

                SettingItem.TILE_EDITING -> Toggle(R.string.settings_tile_editing, settings.tileEditing) { on ->
                    set { it.copy(tileEditing = on) }
                }
            }
        }
    }
}

private enum class Motion(val value: Boolean?, val label: Int) {
    SYSTEM(null, R.string.settings_follow_system),
    REDUCED(true, R.string.settings_motion_reduced),
    FULL(false, R.string.settings_motion_full),
}

@Composable
private fun Heading(text: Int) {
    Text(stringResource(text), Modifier.semantics { heading() })
}

@Composable
private fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(stringResource(label), checked, onChange)
}
