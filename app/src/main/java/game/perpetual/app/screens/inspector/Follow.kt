package game.perpetual.app.screens.inspector

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import game.perpetual.app.map.MapCamera
import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.inspect.tapped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val FOLLOW_EVERY_MS = 100L

/**
 * The person the camera stays with (spec 10.6, 10.9): it ends when the player moves the map or the person is no longer there.
 * Main thread only.
 */
@Stable
class Follower {
    /** A person's id, or -1. */
    var followed by mutableIntStateOf(-1)
        private set

    fun follow(human: Int) {
        followed = human
    }

    fun stop() {
        followed = -1
    }

    /** Moves the camera to where the person is in this picture of the world. */
    fun update(snapshot: Snapshot, camera: MapCamera) {
        val id = followed
        if (id < 0) return
        for (i in 0 until snapshot.humanCount) {
            if (snapshot.humanId[i] != id) continue
            val tile = snapshot.humanTile[i]
            if (camera.centre != tile) camera.goTo(tile)
            return
        }
        stop()
    }
}

/** Keeps the camera with the followed person, as each new picture of the world arrives. */
@Composable
fun FollowCamera(session: SimSession, camera: MapCamera, follower: Follower) {
    val id = follower.followed
    LaunchedEffect(session, camera, follower, id) {
        while (follower.followed >= 0) {
            session.latest.get()?.let { follower.update(it, camera) }
            delay(FOLLOW_EVERY_MS)
        }
    }
}

/**
 * For the map: one finger that drags, or an arrow key, ends the following. A finger that trembles during a long press does not, nor does
 * a pinch, which only zooms. It takes nothing away from the map.
 */
fun Modifier.stopsFollowing(follower: Follower): Modifier = pointerInput(follower) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val finger = event.changes.singleOrNull { it.pressed }
            val away = finger?.takeIf { it.id == down.id }?.let { (it.position - down.position).getDistance() } ?: 0f
            if (away > viewConfiguration.touchSlop) follower.stop()
        } while (event.changes.any { it.pressed })
    }
}.onPreviewKeyEvent {
    if (it.key in listOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)) follower.stop()
    false
}

/** What a tap on the map opens: the only person or animal on the tile, otherwise the tile with everything on it (spec 10.6). */
suspend fun inspectTap(session: SimSession, tile: TileIndex) {
    session.select(whatIsAt(session, tile))
}

/** The tile itself if the world cannot say what is on it: the inspector then tells why. */
private suspend fun whatIsAt(session: SimSession, tile: TileIndex): Ref = try {
    session.query { s, _ -> tapped(s, tile) }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    Ref.Tile(tile)
}

/** A long press (spec 10.9): as a tap, and the camera stays with a person. The star, which marks them for good, is a step of its own. */
suspend fun inspectLongPress(session: SimSession, follower: Follower, tile: TileIndex) {
    val ref = whatIsAt(session, tile)
    session.select(ref)
    if (ref is Ref.Human) follower.follow(ref.id)
}
