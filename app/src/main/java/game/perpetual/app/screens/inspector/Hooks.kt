package game.perpetual.app.screens.inspector

import androidx.compose.runtime.staticCompositionLocalOf
import game.perpetual.app.settings.SettingsStore
import game.perpetual.core.contracts.SimEvent

/**
 * What the screen around the inspector provides, with `CompositionLocalProvider(LocalInspectorHooks provides ...)`. Without it,
 * tile editing is off, End life asks first, and there is no way to the tech tree or the chronicle.
 *
 * [onNode] gets the index of a node that the player tapped; [onGive] the person whom knowledge is to be given to; [onChronicle] the
 * entry about something that is gone.
 */
class InspectorHooks(
    val settings: SettingsStore? = null,
    val follower: Follower? = null,
    val onNode: ((Int) -> Unit)? = null,
    val onGive: ((human: Int) -> Unit)? = null,
    val onChronicle: ((SimEvent) -> Unit)? = null,
)

val LocalInspectorHooks = staticCompositionLocalOf { InspectorHooks() }
