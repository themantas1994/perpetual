package game.perpetual.app.map

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.TileIndex

enum class MapTool { LOOK, PAINT, PLACE }

// Stub until A5: it does nothing and draws an empty box, so that screens which hold the map can be built and tested

class MapCamera {
    val centre: TileIndex get() = 0

    fun zoomBy(factor: Float) = Unit

    fun goTo(tile: TileIndex) = Unit
}

/** [onStroke] is called once, when the finger lifts, with every tile that the brush covered, each once. */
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
) {
    Box(modifier)
}
