package game.perpetual.app.map

import game.perpetual.core.contracts.TileIndex
import kotlin.math.hypot

/**
 * Decides what the fingers on the map mean (spec 10.9). It knows nothing of Android: `mapInput` tells it what the fingers do, with
 * the time of each event, and calls [timeReached] when nothing happened until [deadline]. Times are in milliseconds, points in
 * pixels. Main thread only.
 *
 * | | No tool | Paint | Place |
 * |---|---|---|---|
 * | Tap | [onTap] | [onStroke] | [onTap] |
 * | One finger | moves the map | [onStroke] when it lifts | moves the map |
 * | Two fingers | move and zoom | same | same |
 * | Long press | [onLongPress] | same | same |
 * | Double tap | zooms in | off | off |
 */
internal class MapGestures(
    private val camera: MapCamera,
    /** How far a finger may shake and still be pressing. */
    private val slop: Float,
    private val longPressMillis: Long,
    private val doubleTapMillis: Long,
) {
    var onTap: (TileIndex) -> Unit = {}
    var onLongPress: (TileIndex) -> Unit = {}
    var onStroke: (IntArray) -> Unit = {}
    var brush: Int = 0

    /** Another tool also drops a tap that still waits, so that it is not taken for a tap with the new tool. */
    var tool: MapTool = MapTool.LOOK
        set(value) {
            if (value != field) waiting = null
            field = value
        }

    /** What is being painted, to show it before the finger lifts. */
    @Volatile
    var stroke: StrokeTiles? = null
        private set

    /** When [timeReached] has to be called if nothing else happens before. */
    val deadline: Long?
        get() = when {
            state == State.PRESSED -> pressTime + longPressMillis
            state == State.IDLE -> waiting?.until
            else -> null
        }

    private enum class State {
        IDLE,

        /** One finger that has not moved away yet. */
        PRESSED,
        PAINTING,

        /** Any number of fingers that move the map; two or more also zoom. */
        MOVING,

        /** The long press is done. Nothing more happens until every finger has lifted. */
        DONE,
    }

    private class Finger(val id: Long, var x: Float, var y: Float)

    /** A tap that is a double tap if another one follows. */
    private class Tap(val x: Float, val y: Float, val tile: TileIndex, val until: Long)

    private val fingers = ArrayList<Finger>()
    private var state = State.IDLE
    private var pressX = 0f
    private var pressY = 0f
    private var pressTime = 0L
    private var pressTool = MapTool.LOOK
    private var second = false
    private var waiting: Tap? = null

    /** The finger that paints. It stays the one after a second finger has landed. */
    private var painter = -1L
    private var paintedX = 0f
    private var paintedY = 0f

    // Middle of the fingers and their distance from it, at the last event
    private var middleX = 0f
    private var middleY = 0f
    private var spread = 0f
    private val drift = Drift()

    /** A finger landed. A [mover] moves the map whatever the tool is: the right button of a mouse. */
    fun down(id: Long, x: Float, y: Float, time: Long, mover: Boolean = false) {
        timeReached(time)
        fingers += Finger(id, x, y)
        when {
            fingers.size > 1 -> {
                // Within 150 ms it is a pinch and the stroke was none. Later the stroke stays, but gets no more tiles
                if (state == State.PAINTING && time - pressTime <= PINCH_MILLIS) stroke = null
                if (state != State.DONE) state = State.MOVING
            }

            else -> {
                camera.hold()
                val tap = waiting
                second = tap != null && !mover && hypot(x - tap.x, y - tap.y) <= slop * DOUBLE_TAP_SLOPS
                if (!second) finishTap()
                state = if (mover) State.MOVING else State.PRESSED
                pressX = x
                pressY = y
                pressTime = time
                pressTool = tool
            }
        }
        if (state != State.PRESSED) finishTap()
        measure()
        drift.restart(time, middleX, middleY)
    }

    /** A finger is at another place. [moved] has to follow once every finger of the same event is told. */
    fun track(id: Long, x: Float, y: Float) {
        val finger = fingers.find { it.id == id } ?: return
        finger.x = x
        finger.y = y
    }

    fun moved(time: Long) {
        timeReached(time)
        val finger = fingers.firstOrNull() ?: return
        when (state) {
            State.PRESSED -> if (hypot(finger.x - pressX, finger.y - pressY) > slop) {
                finishTap()
                if (pressTool == MapTool.PAINT) startStroke(finger) else state = State.MOVING
            }

            State.PAINTING -> paintTo(finger.x, finger.y)

            State.MOVING -> {
                val oldX = middleX
                val oldY = middleY
                val oldSpread = spread
                measure()
                camera.pan(middleX - oldX, middleY - oldY)
                if (fingers.size > 1 && oldSpread > 0f && spread > 0f) camera.zoomAt(spread / oldSpread, middleX, middleY)
            }

            State.IDLE, State.DONE -> Unit
        }
        measure()
        drift.add(time, middleX, middleY)
    }

    fun up(id: Long, time: Long) {
        timeReached(time)
        if (!fingers.removeAll { it.id == id }) return
        if (state == State.PRESSED) press(time)
        if (id == painter) finishStroke()
        if (fingers.isEmpty()) {
            if (state == State.MOVING) drift.speed(time) { vx, vy -> camera.fling(vx, vy) }
            state = State.IDLE
        } else {
            measure()
            drift.restart(time, middleX, middleY)
        }
    }

    /** The system took the fingers away: nothing is painted or tapped. */
    fun cancel() {
        fingers.clear()
        stroke = null
        painter = -1
        waiting = null
        state = State.IDLE
    }

    /** It is now [time]. Every other function does this first, so an event that comes late cannot overtake a long press. */
    fun timeReached(time: Long) {
        val end = deadline ?: return
        if (time < end) return
        finishTap()
        if (state == State.PRESSED) {
            state = State.DONE
            camera.tileAt(pressX, pressY).let { if (it >= 0) onLongPress(it) }
        }
    }

    /** A finger pressed and lifted. */
    private fun press(time: Long) {
        val tile = camera.tileAt(pressX, pressY)
        when (pressTool) {
            MapTool.LOOK -> {
                if (second) {
                    waiting = null
                    camera.zoomAt(DOUBLE_TAP_ZOOM, pressX, pressY, eased = true)
                } else if (tile >= 0) {
                    waiting = Tap(pressX, pressY, tile, time + doubleTapMillis).takeIf { tool == MapTool.LOOK }
                }
            }

            MapTool.PLACE -> if (tile >= 0) onTap(tile)

            MapTool.PAINT -> camera.view?.let { view ->
                val x = camera.tileX(pressX)
                val y = camera.tileY(pressY)
                deliver(StrokeTiles(view.side).apply { line(x, y, x, y, brush) })
            }
        }
    }

    /** Gives the first tap, now that it cannot become a double tap any more. */
    private fun finishTap() {
        val tap = waiting ?: return
        waiting = null
        onTap(tap.tile)
    }

    private fun startStroke(finger: Finger) {
        val view = camera.view ?: return
        state = State.PAINTING
        painter = finger.id
        paintedX = pressX
        paintedY = pressY
        stroke = StrokeTiles(view.side)
        paintTo(finger.x, finger.y)
    }

    private fun paintTo(x: Float, y: Float) {
        val stroke = strokeOfThisWorld() ?: return
        stroke.line(camera.tileX(paintedX), camera.tileY(paintedY), camera.tileX(x), camera.tileY(y), brush)
        paintedX = x
        paintedY = y
    }

    private fun finishStroke() {
        strokeOfThisWorld()?.let(::deliver)
        stroke = null
        painter = -1
    }

    private fun strokeOfThisWorld(): StrokeTiles? {
        if (stroke?.side != camera.view?.side) stroke = null
        return stroke
    }

    private fun deliver(stroke: StrokeTiles) {
        val tiles = stroke.tiles()
        if (tiles.isNotEmpty()) onStroke(tiles)
    }

    private fun measure() {
        if (fingers.isEmpty()) return
        var x = 0f
        var y = 0f
        for (f in fingers) {
            x += f.x
            y += f.y
        }
        middleX = x / fingers.size
        middleY = y / fingers.size
        var distance = 0f
        for (f in fingers) distance += hypot(f.x - middleX, f.y - middleY)
        spread = distance / fingers.size
    }

    /** How fast the fingers moved lately. */
    private class Drift {
        private val times = LongArray(SAMPLES)
        private val xs = FloatArray(SAMPLES)
        private val ys = FloatArray(SAMPLES)
        private var count = 0

        fun restart(time: Long, x: Float, y: Float) {
            count = 0
            add(time, x, y)
        }

        fun add(time: Long, x: Float, y: Float) {
            val i = count++ % SAMPLES
            times[i] = time
            xs[i] = x
            ys[i] = y
        }

        /** Gives the speed in pixels a second, unless the fingers rested before they lifted. */
        inline fun speed(time: Long, use: (Float, Float) -> Unit) {
            val last = (count - 1) % SAMPLES
            if (time - times[last] > REST_MILLIS) return
            var first = last
            for (n in 1 until minOf(count, SAMPLES)) {
                val i = (count - 1 - n) % SAMPLES
                if (times[last] - times[i] > LATELY_MILLIS) break
                first = i
            }
            val seconds = (times[last] - times[first]) / 1000f
            if (seconds > 0f) use((xs[last] - xs[first]) / seconds, (ys[last] - ys[first]) / seconds)
        }
    }

    private companion object {
        /** A second finger that lands this soon was meant for a pinch (spec 10.9). */
        const val PINCH_MILLIS = 150L
        const val DOUBLE_TAP_ZOOM = 2f

        /** How far apart two taps may be, in slops. */
        const val DOUBLE_TAP_SLOPS = 8f
        const val SAMPLES = 16
        const val LATELY_MILLIS = 80L
        const val REST_MILLIS = 50L
    }
}
