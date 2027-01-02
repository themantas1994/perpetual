package game.perpetual.app.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import android.view.Choreographer
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.Palette
import java.io.FileNotFoundException

/**
 * The view that the map is drawn in. It looks for a new snapshot or a camera that moved, and asks for a picture only then
 * (spec 9.5). It looks at every frame of the screen while something goes on, otherwise about 30 times a second, which is as often
 * as there can be a new snapshot.
 */
@SuppressLint("ViewConstructor") // Never made from a layout file
internal class MapSurface(context: Context, private val session: SimSession, private val camera: MapCamera) : GLSurfaceView(context) {
    /** Where to find what is being painted. */
    @Volatile
    var gestures: MapGestures? = null

    /** Which colours the ground is drawn in. */
    @Volatile
    var palette: Palette = Palette.DEFAULT
        set(value) {
            if (value == field) return
            field = value
            wake()
        }

    val renderer = MapRenderer(
        latest = { session.latest.get() },
        speed = { session.status.value.speed },
        camera = { camera.view },
        stroke = { gestures?.stroke },
        loadAtlas = { loadAtlas(context) },
        safe = { palette == Palette.COLOUR_BLIND_SAFE },
    )

    private val pace = FramePace()
    private val seen = Seen()
    private var seenView: CameraView? = null
    private var seenStroke: StrokeTiles? = null
    private var seenStrokeVersion = 0
    private var seenPalette = Palette.DEFAULT

    private var started = false
    private var waitsForFrame = false
    private val frame = Choreographer.FrameCallback {
        waitsForFrame = false
        look(it)
    }
    private val slowLook = Runnable { look(System.nanoTime()) }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO // MapView speaks for it
    }

    /** The app is on the screen. */
    fun start() {
        started = true
        onResume()
        wake()
    }

    /** The app left the screen. The graphics memory is given back, the atlas included (spec 9.6). */
    fun stop() {
        started = false
        sleep()
        onPause()
    }

    /** Something may have changed: looks at the next frame. */
    fun wake() {
        if (!started || !isAttachedToWindow || waitsForFrame) return
        removeCallbacks(slowLook)
        waitsForFrame = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        wake()
    }

    override fun onDetachedFromWindow() {
        sleep()
        super.onDetachedFromWindow()
    }

    private fun sleep() {
        removeCallbacks(slowLook)
        Choreographer.getInstance().removeFrameCallback(frame)
        waitsForFrame = false
    }

    private fun look(now: Long) {
        val snapshot = session.latest.get()
        if (snapshot != null) camera.world(snapshot.side)
        camera.advance(now)
        if (pace.draw(now, session.status.value.frameCap, changed(), renderer.blendEnds)) requestRender()
        if (camera.moving || pace.busy(now)) wake() else postDelayed(slowLook, SLOW_LOOK_MILLIS)
    }

    private fun changed(): Boolean {
        val view = camera.view
        val stroke = gestures?.stroke
        val version = stroke?.version ?: 0
        val same = view === seenView && stroke === seenStroke && version == seenStrokeVersion && palette == seenPalette
        seenPalette = palette
        seenView = view
        seenStroke = stroke
        seenStrokeVersion = version
        return seen.isNew(session.latest.get()) || !same
    }

    private companion object {
        const val SLOW_LOOK_MILLIS = 33L

        /** The art in assets/sprites, or the placeholders as long as there is none. */
        fun loadAtlas(context: Context): Bitmap {
            val size = AtlasLayout.SIZE
            val file = try {
                context.assets.open("atlas.png")
            } catch (_: FileNotFoundException) {
                return Bitmap.createBitmap(placeholderAtlas(), size, size, Bitmap.Config.ARGB_8888)
            }
            val bitmap = checkNotNull(file.use(BitmapFactory::decodeStream)) { "atlas.png cannot be read" }
            check(bitmap.width == size && bitmap.height == size) { "atlas.png is not $size x $size pixels" }
            return bitmap
        }
    }
}
