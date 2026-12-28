package game.perpetual.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import game.perpetual.app.session.SessionLifecycle
import game.perpetual.app.ui.PerpetualTheme
import game.perpetual.app.ui.isDark

/** The app's only activity. */
class MainActivity : ComponentActivity() {
    internal val game: GameModel by viewModels {
        viewModelFactory { initializer { GameModel((application as PerpetualApp).container) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        game.session?.let { lifecycle.addObserver(SessionLifecycle(it) { isChangingConfigurations }) }
        setContent {
            val settings by game.container.settings.current.collectAsStateWithLifecycle()
            val dark = isDark(settings.theme)
            LaunchedEffect(dark) {
                // The clock and the battery have to be seen on the theme that the player chose, not on the phone's
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            PerpetualTheme(settings.theme) {
                Surface(Modifier.fillMaxSize()) { Game(game, Modifier.safeDrawingPadding()) }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        game.session?.trimMemory(level)
    }
}
