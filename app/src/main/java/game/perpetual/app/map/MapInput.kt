package game.perpetual.app.map

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.pow

/** Tells [gestures] what fingers and the mouse do. [onLanded] runs when a finger lands, [onChange] after every event. */
internal fun Modifier.mapInput(gestures: MapGestures, camera: MapCamera, onLanded: () -> Unit, onChange: () -> Unit): Modifier =
    pointerInput(gestures, camera) {
        try {
            awaitPointerEventScope {
                var time = 0L
                while (true) {
                    val deadline = gestures.deadline
                    val event = if (deadline == null) {
                        awaitPointerEvent()
                    } else {
                        withTimeoutOrNull((deadline - time).coerceAtLeast(1)) { awaitPointerEvent() }
                    }
                    if (event == null) {
                        time = deadline ?: time
                        gestures.timeReached(time)
                    } else {
                        time = event.changes.maxOf { it.uptimeMillis }
                        if (event.type == PointerEventType.Scroll) wheel(event, camera) else gestures.follow(event, time, onLanded)
                    }
                    onChange()
                }
            }
        } finally {
            gestures.cancel()
        }
    }

/** Arrow keys move the map. [worldKeys] handles the other keys of spec 10.9, which this leaves alone. */
internal fun Modifier.mapKeys(camera: MapCamera, onChange: () -> Unit): Modifier = onKeyEvent {
    val (right, down) = when (it.key) {
        Key.DirectionLeft -> -1f to 0f
        Key.DirectionRight -> 1f to 0f
        Key.DirectionUp -> 0f to -1f
        Key.DirectionDown -> 0f to 1f
        else -> return@onKeyEvent false
    }
    if (it.type == KeyEventType.KeyDown) {
        camera.nudge(right, down)
        onChange()
    }
    true
}

/** What the other keys of spec 10.9 ask for. [Speed.number] is 1 to 4, the speed buttons after Pause. */
internal sealed interface MapKey {
    data object Pause : MapKey

    data class Speed(val number: Int) : MapKey

    data object Undo : MapKey
}

internal fun mapKey(key: Key, ctrl: Boolean): MapKey? = when {
    ctrl -> MapKey.Undo.takeIf { key == Key.Z }
    key == Key.Spacebar -> MapKey.Pause
    key == Key.One || key == Key.NumPad1 -> MapKey.Speed(1)
    key == Key.Two || key == Key.NumPad2 -> MapKey.Speed(2)
    key == Key.Three || key == Key.NumPad3 -> MapKey.Speed(3)
    key == Key.Four || key == Key.NumPad4 -> MapKey.Speed(4)
    else -> null
}

/** Space, 1 to 4 and Ctrl+Z, for the screen around the map. A text field or button that uses a key keeps it. */
internal fun Modifier.worldKeys(onKey: (MapKey) -> Unit): Modifier = onKeyEvent {
    if (it.type != KeyEventType.KeyDown || it.isAltPressed || it.isMetaPressed) return@onKeyEvent false
    val key = mapKey(it.key, it.isCtrlPressed) ?: return@onKeyEvent false
    // A key that is held down does not flicker between pause and play
    if (it.nativeKeyEvent.repeatCount == 0) onKey(key)
    true
}

private fun MapGestures.follow(event: PointerEvent, time: Long, onLanded: () -> Unit) {
    var moved = false
    for (change in event.changes) {
        if (!change.pressed || !change.previousPressed) continue
        // A fast stroke has several places in one event. With one finger they are followed one by one, so that curves stay round
        if (event.changes.size == 1) {
            for (h in change.historical) {
                track(change.id.value, h.position.x, h.position.y)
                moved(h.uptimeMillis)
            }
        }
        track(change.id.value, change.position.x, change.position.y)
        moved = true
    }
    if (moved) moved(time)
    for (change in event.changes) {
        if (change.changedToDownIgnoreConsumed()) {
            val mover = change.type == PointerType.Mouse && event.buttons.isSecondaryPressed
            down(change.id.value, change.position.x, change.position.y, time, mover)
            onLanded()
        } else if (change.changedToUpIgnoreConsumed()) {
            // Compose reports a gesture that the system cancelled as fingers that lift but are used already
            if (change.isConsumed) cancel() else up(change.id.value, time)
        }
        change.consume()
    }
}

/** One click of the wheel away from the player zooms in, around the pointer. */
private fun wheel(event: PointerEvent, camera: MapCamera) {
    for (change in event.changes) {
        camera.zoomAt(WHEEL_ZOOM.pow(-change.scrollDelta.y), change.position.x, change.position.y)
        change.consume()
    }
}

private const val WHEEL_ZOOM = 1.2f
