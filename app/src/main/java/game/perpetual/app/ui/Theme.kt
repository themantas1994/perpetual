package game.perpetual.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import game.perpetual.app.settings.Theme

@Composable
fun isDark(theme: Theme): Boolean = when (theme) {
    Theme.SYSTEM -> isSystemInDarkTheme()
    Theme.LIGHT -> false
    Theme.DARK -> true
}

/** The colours of Material 3, light or dark as the player chose. */
@Composable
fun PerpetualTheme(theme: Theme, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isDark(theme)) darkColorScheme() else lightColorScheme(), content = content)
}
