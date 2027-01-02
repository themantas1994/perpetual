package game.perpetual.app.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the screens show what has to do with Perpetuals. `AppScreens` says no until stage 4, in which assignment J4 joins them and
 * takes this away.
 */
val LocalPerpetuals = staticCompositionLocalOf { true }
