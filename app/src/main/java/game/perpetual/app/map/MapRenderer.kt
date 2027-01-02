package game.perpetual.app.map

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.Snapshot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Draws the newest snapshot. Every function runs on the render thread; the ones it is made with are called there too.
 *
 * The graphics chip forgets everything when the app leaves the screen or its context is lost. [onSurfaceCreated] is then called
 * again, and the next frame makes the textures again from the latest snapshot (spec 11.2).
 */
internal class MapRenderer(
    private val latest: () -> Snapshot?,
    private val speed: () -> Speed,
    private val camera: () -> CameraView?,
    private val stroke: () -> StrokeTiles?,
    private val loadAtlas: () -> Bitmap,
    /** Whether the ground is drawn in the colour-blind safe palette. */
    private val safe: () -> Boolean = { false },
) : GLSurfaceView.Renderer {
    /** Until this time of `System.nanoTime` the picture changes by itself, because creatures walk. */
    val blendEnds: Long get() = crowd.blendEnds

    /** How often the graphics chip started from nothing. */
    @Volatile
    var starts: Int = 0
        private set

    private val crowd = Crowd()
    private val crowdSeen = Seen()

    /** Goes up when [crowd] changes. */
    private var crowdVersion = 0

    private val picked = ByteArray(Crowd.MOST * Crowd.BYTES)
    private val pickedBuffer = direct(picked.size)
    private var tileBuffer = direct(0)
    private var densities = ByteArray(0)

    private var windowWidth = 1
    private var windowHeight = 1

    // What the graphics chip holds. All of it is set back in onSurfaceCreated
    private lateinit var groundProgram: Program
    private lateinit var crowdProgram: Program
    private var groundShape = 0
    private var crowdShape = 0
    private var crowdBuffer = 0
    private val groundTexture = TileTexture(unit = 0, GLES30.GL_RGBA8, GLES30.GL_RGBA, bytes = 4)
    private val overlayTexture = TileTexture(unit = 1, GLES30.GL_R8UI, GLES30.GL_RED_INTEGER, bytes = 1)
    private val densityTexture = TileTexture(unit = 2, GLES30.GL_RG8, GLES30.GL_RG, bytes = 2)
    private val strokeTexture = TileTexture(unit = 3, GLES30.GL_R8, GLES30.GL_RED, bytes = 1)
    private val tilesSeen = Seen()
    private var densityVersion = -1
    private var shownStroke: StrokeTiles? = null
    private var strokeVersion = -1
    private var pickedView: CameraView? = null
    private var pickedVersion = -1
    private var sprites = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        groundProgram = Program(Shaders.GROUND_VERTEX, Shaders.GROUND_FRAGMENT)
        crowdProgram = Program(Shaders.CROWD_VERTEX, Shaders.CROWD_FRAGMENT)
        groundShape = newName(GLES30::glGenVertexArrays)
        makeCrowdShape()

        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        for (t in listOf(groundTexture, overlayTexture, densityTexture, strokeTexture)) t.create()
        tilesSeen.forget()
        densityVersion = -1
        shownStroke = null
        pickedView = null
        makeAtlas()

        groundProgram.use()
        for ((name, unit) in listOf("uGround" to 0, "uOverlay" to 1, "uCrowd" to 2, "uStroke" to 3, "uAtlas" to ATLAS_UNIT)) {
            GLES30.glUniform1i(groundProgram[name], unit)
        }
        crowdProgram.use()
        GLES30.glUniform1i(crowdProgram["uAtlas"], ATLAS_UNIT)

        GLES30.glDisable(GLES30.GL_DITHER)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glClearColor(0.07f, 0.08f, 0.10f, 1f)
        starts++
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        windowWidth = width
        windowHeight = height
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        val now = System.nanoTime()
        val s = latest() ?: return
        // The simulation fills this snapshot again soon, so everything needed is copied from it first
        if (crowdSeen.isNew(s)) {
            crowd.take(s, now, speed())
            crowdVersion++
        }
        if (tilesSeen.isNew(s)) copyTiles(s)
        val view = camera() ?: return
        // The camera learns of another world a moment later. Then this is called again
        if (view.side != s.side) return

        val detail = Detail.at(view.scale)
        if (detail == Detail.TINT) copyDensity(view.side)
        val stroke = stroke()?.takeIf { it.side == view.side }
        if (stroke != null) copyStroke(stroke)
        drawGround(view, detail == Detail.TINT, stroke != null)
        if (detail != Detail.TINT) drawCrowd(view, detail, crowd.blend(now))
    }

    private fun drawGround(view: CameraView, showCrowd: Boolean, showStroke: Boolean) {
        val p = groundProgram
        p.use()
        p.look(view)
        GLES30.glUniform1i(p["uSide"], view.side)
        GLES30.glUniform1i(p["uLevel"], AtlasLayout.level(view.scale))
        GLES30.glUniform1i(p["uShowCrowd"], if (showCrowd) 1 else 0)
        GLES30.glUniform1i(p["uShowStroke"], if (showStroke) 1 else 0)
        GLES30.glUniform1i(p["uSafe"], if (safe()) 1 else 0)
        GLES30.glBindVertexArray(groundShape)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun drawCrowd(view: CameraView, detail: Detail, blend: Float) {
        if (pickedView !== view || pickedVersion != crowdVersion) {
            pickedView = view
            pickedVersion = crowdVersion
            sprites = crowd.pick(view, dots = detail == Detail.DOTS, picked)
            val size = sprites * Crowd.BYTES
            pickedBuffer.clear()
            pickedBuffer.put(picked, 0, size).flip()
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, crowdBuffer)
            // New storage each time, so that this does not wait for a frame that is still being drawn from the old one
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, picked.size, null, GLES30.GL_STREAM_DRAW)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, size, pickedBuffer)
        }
        if (sprites == 0) return
        val p = crowdProgram
        p.use()
        p.look(view)
        GLES30.glUniform1f(p["uBlend"], blend)
        GLES30.glUniform1f(p["uLevel"], AtlasLayout.level(view.scale).toFloat())
        GLES30.glBindVertexArray(crowdShape)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, sprites)
    }

    private fun Program.look(view: CameraView) {
        GLES30.glUniform2f(this["uCentre"], view.x, view.y)
        GLES30.glUniform2f(this["uWindow"], windowWidth.toFloat(), windowHeight.toFloat())
        GLES30.glUniform1f(this["uScale"], view.scale)
    }

    private fun copyTiles(s: Snapshot) {
        val tiles = s.side * s.side
        if (tileBuffer.capacity() < tiles * 4) tileBuffer = direct(tiles * 4)
        tileBuffer.clear()
        tileBuffer.asIntBuffer().put(s.tileColour)
        groundTexture.fill(s.side, tileBuffer)
        fill(overlayTexture, s.side, s.overlay)
    }

    private fun copyDensity(side: Int) {
        if (densityVersion == crowdVersion) return
        densityVersion = crowdVersion
        if (densities.size != side * side * 2) densities = ByteArray(side * side * 2)
        crowd.density(densities)
        fill(densityTexture, side, densities)
    }

    private fun copyStroke(stroke: StrokeTiles) {
        val version = stroke.version
        if (stroke === shownStroke && version == strokeVersion) return
        shownStroke = stroke
        strokeVersion = version
        fill(strokeTexture, stroke.side, stroke.covered)
    }

    private fun fill(texture: TileTexture, side: Int, bytes: ByteArray) {
        tileBuffer.clear()
        tileBuffer.put(bytes).flip()
        texture.fill(side, tileBuffer)
    }

    private fun makeCrowdShape() {
        crowdShape = newName(GLES30::glGenVertexArrays)
        crowdBuffer = newName(GLES30::glGenBuffers)
        GLES30.glBindVertexArray(crowdShape)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, crowdBuffer)
        for (part in 0..1) {
            GLES30.glEnableVertexAttribArray(part)
            GLES30.glVertexAttribIPointer(part, 4, GLES30.GL_UNSIGNED_BYTE, Crowd.BYTES, part * 4)
            GLES30.glVertexAttribDivisor(part, 1)
        }
        GLES30.glBindVertexArray(0)
    }

    private fun makeAtlas() {
        val bitmap = loadAtlas()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + ATLAS_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, newName(GLES30::glGenTextures))
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST_MIPMAP_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAX_LEVEL, AtlasLayout.LEVELS)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bitmap.recycle()
    }

    /** A texture with one pixel for each tile. It keeps its place in [unit], so nothing has to be bound for drawing. */
    private class TileTexture(private val unit: Int, private val storage: Int, private val format: Int, private val bytes: Int) {
        private var side = 0

        fun create() {
            side = 0
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, newName(GLES30::glGenTextures))
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            // Never left empty: a texture without a picture must not be asked for a pixel
            fill(1, direct(bytes))
        }

        fun fill(side: Int, pixels: ByteBuffer) {
            pixels.position(0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            val type = GLES30.GL_UNSIGNED_BYTE
            if (side == this.side) {
                GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, side, side, format, type, pixels)
            } else {
                this.side = side
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, storage, side, side, 0, format, type, pixels)
            }
        }
    }

    private class Program(vertex: String, fragment: String) {
        private val name = GLES30.glCreateProgram()
        private val places = HashMap<String, Int>()

        init {
            for ((type, source) in listOf(GLES30.GL_VERTEX_SHADER to vertex, GLES30.GL_FRAGMENT_SHADER to fragment)) {
                val shader = GLES30.glCreateShader(type)
                GLES30.glShaderSource(shader, source)
                GLES30.glCompileShader(shader)
                val done = IntArray(1)
                GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, done, 0)
                check(done[0] != 0) { "a shader does not compile: ${GLES30.glGetShaderInfoLog(shader)}" }
                GLES30.glAttachShader(name, shader)
                GLES30.glDeleteShader(shader)
            }
            GLES30.glLinkProgram(name)
            val done = IntArray(1)
            GLES30.glGetProgramiv(name, GLES30.GL_LINK_STATUS, done, 0)
            check(done[0] != 0) { "a program does not link: ${GLES30.glGetProgramInfoLog(name)}" }
        }

        fun use() = GLES30.glUseProgram(name)

        operator fun get(uniform: String): Int = places.getOrPut(uniform) { GLES30.glGetUniformLocation(name, uniform) }
    }

    private companion object {
        const val ATLAS_UNIT = 4

        fun direct(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())

        inline fun newName(make: (Int, IntArray, Int) -> Unit): Int = IntArray(1).also { make(1, it, 0) }[0]
    }
}
