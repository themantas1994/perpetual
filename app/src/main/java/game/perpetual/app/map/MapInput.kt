package game.perpetual.app.map

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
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

/** Arrow keys move the map. The screen handles the other keys of spec 10.9, which this leaves alone. */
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
