package game.perpetual.app.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import game.perpetual.core.contracts.TileIndex
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

/**
 * What the camera sees: ([x], [y]) in tiles is the middle of a window of [width] x [height] pixels, at [scale] pixels a tile, on a
 * map of [side] x [side] tiles. It never changes, so the render thread can use it while the next one is made.
 */
internal class CameraView(val x: Float, val y: Float, val scale: Float, val width: Int, val height: Int, val side: Int)

/**
 * Where the player looks. The screen that shows the map makes one and keeps it, in a `ViewModel` if the place should outlast a
 * rotation. Main thread only.
 *
 * The middle of the window always stays on the map. The edge of the map can therefore be moved to the middle, out from under a
 * sheet.
 */
@Stable
class MapCamera {
    /** The tile in the middle of the window. A composable that reads it is composed again when it changes. */
    var centre: TileIndex by mutableIntStateOf(0)
        private set

    /** Null until both the world and the window are known. A new object whenever something changed. */
    @Volatile
    internal var view: CameraView? = null
        private set

    /** Then the camera jumps instead of easing. */
    internal var reduceMotion: Boolean = false

    internal val moving: Boolean get() = travelling || zooming || speedX != 0f || speedY != 0f

    private var side = 0
    private var width = 0
    private var height = 0
    private var x = 0f
    private var y = 0f
    private var scale = 0f

    /** A tile asked for before the world was known. */
    private var start: TileIndex = -1

    // Easing towards a place
    private var travelling = false
    private var toX = 0f
    private var toY = 0f

    // Easing towards a zoom, around a point of the window
    private var zooming = false
    private var toScale = 0f
    private var zoomX = 0f
    private var zoomY = 0f

    /** How fast the map goes on after a finger let it go, in pixels a second. */
    private var speedX = 0f
    private var speedY = 0f

    private var lastFrame = NEVER

    /** Zooms in for a [factor] above 1 and out below it, around the middle of the window. */
    fun zoomBy(factor: Float) = zoomAt(factor, width / 2f, height / 2f, eased = true)

    /** Moves [tile] to the middle of the window. A tile that the map does not have is ignored. */
    fun goTo(tile: TileIndex) {
        if (tile < 0) return
        if (view == null) {
            start = tile
            centre = tile
            return
        }
        if (tile >= side * side) return
        travelTo(tile % side + 0.5f, tile / side + 0.5f)
    }

    /** The map has [side] tiles a side. Another size than before is another world, seen from its middle. */
    internal fun world(side: Int) {
        if (side == this.side) return
        this.side = side
        scale = 0f
        begin()
    }

    /** The window has this size in pixels. */
    internal fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || (width == this.width && height == this.height)) return
        this.width = width
        this.height = height
        if (scale == 0f) begin() else show()
    }

    /** The tile under a point of the window, or -1 beside the map. */
    internal fun tileAt(px: Float, py: Float): TileIndex {
        if (view == null) return -1
        val tx = floor(tileX(px)).toInt()
        val ty = floor(tileY(py)).toInt()
        return if (tx in 0 until side && ty in 0 until side) ty * side + tx else -1
    }

    internal fun tileX(px: Float): Float = x + (px - width / 2f) / scale

    internal fun tileY(py: Float): Float = y + (py - height / 2f) / scale

    /** Stops where it is: a finger landed. */
    internal fun hold() {
        travelling = false
        zooming = false
        speedX = 0f
        speedY = 0f
        lastFrame = NEVER
    }

    /** Moves the map by this many pixels, as a finger does. */
    internal fun pan(dx: Float, dy: Float) {
        if (view == null) return
        x -= dx / scale
        y -= dy / scale
        show()
    }

    /** Zooms and keeps the spot at ([px], [py]) where it is, as far as the middle can stay on the map. */
    internal fun zoomAt(factor: Float, px: Float, py: Float, eased: Boolean = false) {
        if (view == null || !(factor > 0f)) return
        val wanted = ((if (zooming) toScale else scale) * factor).coerceIn(FARTHEST, CLOSEST)
        if (eased && !reduceMotion) {
            zooming = true
            toScale = wanted
            zoomX = px
            zoomY = py
        } else {
            zooming = false
            scaleTo(wanted, px, py)
            show()
        }
    }

    /** Lets the map go on at this speed, in pixels a second, and ease to a stop. */
    internal fun fling(vx: Float, vy: Float) {
        if (reduceMotion || view == null || hypot(vx, vy) < SLOWEST) return
        travelling = false
        speedX = vx
        speedY = vy
    }

    /** One press of an arrow key: 1 is right or down, -1 left or up. */
    internal fun nudge(right: Float, down: Float) {
        if (view == null) return
        val step = min(width, height) / KEY_STEPS / scale
        travelTo((if (travelling) toX else x) + right * step, (if (travelling) toY else y) + down * step)
    }

    /** Moves on to the time [nanos] of a frame. */
    internal fun advance(nanos: Long) {
        if (!moving) return
        val seconds = if (lastFrame == NEVER) 0f else ((nanos - lastFrame) / 1e9f).coerceIn(0f, LONGEST_FRAME)
        lastFrame = nanos
        if (seconds == 0f) return
        val part = 1 - exp(-seconds / EASE_SECONDS)
        if (zooming) {
            val near = abs(toScale / scale - 1) < 0.002f
            // On the way to a place the zoom is around the middle, so that the place is not missed
            val px = if (travelling) width / 2f else zoomX
            val py = if (travelling) height / 2f else zoomY
            scaleTo(if (near) toScale else scale + (toScale - scale) * part, px, py)
            if (near) zooming = false
        }
        if (travelling) {
            val near = hypot(toX - x, toY - y) * scale < 0.5f
            x = if (near) toX else x + (toX - x) * part
            y = if (near) toY else y + (toY - y) * part
            if (near) travelling = false
        }
        if (speedX != 0f || speedY != 0f) {
            x -= speedX * seconds / scale
            y -= speedY * seconds / scale
            val slower = exp(-seconds / FLING_SECONDS)
            speedX *= slower
            speedY *= slower
            if (hypot(speedX, speedY) < SLOWEST) {
                speedX = 0f
                speedY = 0f
            }
        }
        if (!moving) lastFrame = NEVER
        show()
    }

    private fun travelTo(tx: Float, ty: Float) {
        speedX = 0f
        speedY = 0f
        toX = onMap(tx)
        toY = onMap(ty)
        travelling = !reduceMotion
        if (reduceMotion) {
            x = toX
            y = toY
            show()
        }
    }

    private fun scaleTo(wanted: Float, px: Float, py: Float) {
        val fixedX = tileX(px)
        val fixedY = tileY(py)
        scale = wanted
        x = fixedX - (px - width / 2f) / scale
        y = fixedY - (py - height / 2f) / scale
    }

    private fun begin() {
        if (side == 0 || width == 0) return
        hold()
        scale = (maxOf(width, height).toFloat() / side).coerceIn(FARTHEST, CLOSEST)
        x = side / 2f
        y = x
        if (start in 0 until side * side) {
            x = start % side + 0.5f
            y = start / side + 0.5f
        }
        start = -1
        show()
    }

    private fun onMap(v: Float) = v.coerceIn(0.5f, side - 0.5f)

    private fun show() {
        x = onMap(x)
        y = onMap(y)
        view = CameraView(x, y, scale, width, height, side)
        centre = y.toInt() * side + x.toInt()
    }

    private companion object {
        /** Pixels a tile (spec 10.9). */
        const val FARTHEST = 2f
        const val CLOSEST = 96f

        /** After this time about a third of the way is left. */
        const val EASE_SECONDS = 0.1f
        const val FLING_SECONDS = 0.3f

        /** Pixels a second. */
        const val SLOWEST = 20f

        /** A longer pause between frames, in seconds, counts as this. */
        const val LONGEST_FRAME = 0.05f

        /** Presses of an arrow key to cross the shorter side of the window. */
        const val KEY_STEPS = 8f
        const val NEVER = Long.MIN_VALUE
    }
}
