package game.perpetual.app.map

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.Palette
import game.perpetual.core.contracts.TileIndex

/** What a tap or a finger on the map does (spec 10.9). */
enum class MapTool { LOOK, PAINT, PLACE }

/**
 * The map, with its gestures. It draws `session.latest` and learns of a new snapshot by itself.
 *
 * - [onTap]: a tap with [MapTool.LOOK] or [MapTool.PLACE].
 * - [onLongPress]: with every tool.
 * - [onStroke]: only with [MapTool.PAINT], once, when the finger lifts, with every tile that the brush covered, each once and in the
 *   order of the map. A tap paints too. [brush] is the radius of the brush, 0 to 8.
 *
 * None of them is called for a place beside the map. The map takes the focus when it appears; the arrow keys move it and other keys
 * go on to the screen. The map has no text for TalkBack: give it one through [modifier]. [palette] recolours the ground.
 */
@Composable
fun MapView(
    session: SimSession,
    camera: MapCamera,
    tool: MapTool,
    brush: Int,
    reduceMotion: Boolean,
    onTap: (TileIndex) -> Unit,
    onLongPress: (TileIndex) -> Unit,
    onStroke: (IntArray) -> Unit,
    modifier: Modifier = Modifier,
    palette: Palette = Palette.DEFAULT,
) {
    val context = LocalContext.current
    val touch = LocalViewConfiguration.current
    val surface = remember(context, session, camera) { MapSurface(context, session, camera) }
    val gestures = remember(touch, camera) {
        MapGestures(camera, touch.touchSlop, touch.longPressTimeoutMillis, touch.doubleTapTimeoutMillis)
    }
    val focus = remember { FocusRequester() }
    SideEffect {
        gestures.tool = tool
        gestures.brush = brush
        gestures.onTap = onTap
        gestures.onLongPress = onLongPress
        gestures.onStroke = onStroke
        camera.reduceMotion = reduceMotion
        surface.gestures = gestures
        surface.palette = palette
    }
    LifecycleStartEffect(surface) {
        surface.start()
        onStopOrDispose { surface.stop() }
    }
    // So that the keys of spec 10.9 work before the map was ever touched
    LaunchedEffect(surface) { focus.requestFocus() }
    Box(
        modifier
            .onSizeChanged {
                camera.resize(it.width, it.height)
                surface.wake()
            }
            .mapKeys(camera, surface::wake)
            .focusRequester(focus)
            .focusable()
            .mapInput(gestures, camera, onLanded = { focus.requestFocus() }, onChange = surface::wake),
    ) {
        key(surface) { AndroidView({ surface }, Modifier.fillMaxSize()) }
    }
}
