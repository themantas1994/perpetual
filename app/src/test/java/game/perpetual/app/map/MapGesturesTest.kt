package game.perpetual.app.map

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource

class MapGesturesTest {
    private val events = ArrayList<String>()
    private val strokes = ArrayList<IntArray>()

    /** 100 x 100 tiles of 10 pixels, so the point (x, y) is on tile (x / 10, y / 10). */
    private val camera = MapCamera().apply {
        world(100)
        resize(1000, 1000)
    }
    private val scale get() = camera.view!!.scale
    private val gestures = MapGestures(camera, slop = 16f, longPressMillis = 400, doubleTapMillis = 300).apply {
        onTap = { events += "tap $it" }
        onLongPress = { events += "long $it" }
        onStroke = {
            events += "stroke"
            strokes += it
        }
    }

    private fun tile(x: Int, y: Int) = y * 100 + x

    private fun MapGestures.move(id: Long, x: Float, y: Float, time: Long) {
        track(id, x, y)
        moved(time)
    }

    private fun MapGestures.tap(x: Float, y: Float, time: Long) {
        down(1, x, y, time)
        up(1, time + 50)
    }

    // Tap

    @Test
    fun `a tap inspects once it cannot become a double tap`() {
        gestures.tap(205f, 305f, 0)
        assertEquals(emptyList<String>(), events)
        assertEquals(350L, gestures.deadline)
        gestures.timeReached(350)
        assertEquals(listOf("tap ${tile(20, 30)}"), events)
        assertNull(gestures.deadline)
    }

    @Test
    fun `a tap with a tool on does not wait`() {
        gestures.tool = MapTool.PLACE
        gestures.tap(205f, 305f, 0)
        gestures.tap(205f, 305f, 100)
        assertEquals(List(2) { "tap ${tile(20, 30)}" }, events)
        assertEquals(10f, scale) // double tap is off
    }

    @Test
    fun `a tap with the paint tool paints the brush at the spot and does not inspect`() {
        gestures.tool = MapTool.PAINT
        gestures.brush = 1
        gestures.tap(205f, 305f, 0)
        assertEquals(listOf("stroke"), events)
        assertArrayEquals(intArrayOf(tile(20, 29), tile(19, 30), tile(20, 30), tile(21, 30), tile(20, 31)), strokes.single())
    }

    @Test
    fun `a tap beside the map does nothing`() {
        camera.pan(1e6f, 0f)
        for (tool in MapTool.entries) {
            gestures.tool = tool
            gestures.tap(5f, 500f, 0)
            gestures.timeReached(5_000)
        }
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a double tap zooms in on the spot and does not inspect`() {
        gestures.tap(205f, 305f, 0)
        gestures.tap(215f, 305f, 200)
        gestures.timeReached(5_000)
        assertEquals(emptyList<String>(), events)
        var now = 0L
        while (camera.moving) camera.advance(now).also { now += 16_000_000 }
        assertEquals(20f, scale, 0.001f)
        assertEquals(tile(21, 30), camera.tileAt(215f, 305f))
    }

    @Test
    fun `two taps far apart or slowly are two taps`() {
        gestures.tap(205f, 305f, 0)
        gestures.tap(805f, 805f, 100)
        gestures.timeReached(450)
        gestures.tap(805f, 805f, 900)
        gestures.timeReached(1250)
        assertEquals(listOf("tap ${tile(20, 30)}", "tap ${tile(80, 80)}", "tap ${tile(80, 80)}"), events)
        assertFalse(camera.moving)
    }

    @Test
    fun `a tap followed at once by a drag still inspects`() {
        gestures.tap(205f, 305f, 0)
        gestures.down(1, 205f, 305f, 150)
        gestures.move(1, 305f, 305f, 200)
        assertEquals(listOf("tap ${tile(20, 30)}"), events)
    }

    @Test
    fun `choosing a tool drops a tap that still waits`() {
        gestures.tap(205f, 305f, 0)
        gestures.tool = MapTool.PLACE
        gestures.timeReached(5_000)
        assertEquals(emptyList<String>(), events)
    }

    // Long press

    @ParameterizedTest
    @EnumSource(MapTool::class)
    fun `a long press inspects with every tool and paints nothing`(tool: MapTool) {
        gestures.tool = tool
        gestures.down(1, 205f, 305f, 1_000)
        gestures.move(1, 210f, 305f, 1_200) // within the slop
        assertEquals(1_400L, gestures.deadline)
        gestures.timeReached(1_400)
        assertEquals(listOf("long ${tile(20, 30)}"), events)
        gestures.move(1, 600f, 600f, 1_600)
        gestures.up(1, 1_700)
        gestures.timeReached(9_000)
        assertEquals(listOf("long ${tile(20, 30)}"), events)
        assertEquals(50f, camera.view!!.x)
    }

    @Test
    fun `an event that comes after the time of the long press does not lose it`() {
        gestures.down(1, 205f, 305f, 0)
        gestures.up(1, 450)
        assertEquals(listOf("long ${tile(20, 30)}"), events)
    }

    // One-finger drag

    @ParameterizedTest
    @EnumSource(MapTool::class, names = ["LOOK", "PLACE"])
    fun `a drag moves the map without the slop as a jump`(tool: MapTool) {
        gestures.tool = tool
        gestures.down(1, 500f, 500f, 0)
        gestures.move(1, 510f, 500f, 10)
        assertEquals(50f, camera.view!!.x)
        gestures.move(1, 520f, 500f, 20)
        gestures.move(1, 620f, 500f, 30)
        assertEquals(40f, camera.view!!.x, 0.001f)
        gestures.up(1, 600)
        assertFalse(camera.moving, "the finger rested before it lifted")
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a quick drag goes on after the finger lifts, and the next finger stops it`() {
        gestures.down(1, 500f, 500f, 0)
        for (i in 1..10) gestures.move(1, 500f + 20 * i, 500f, 10L * i)
        gestures.up(1, 105)
        assertTrue(camera.moving)
        gestures.down(1, 500f, 500f, 200)
        assertFalse(camera.moving)
    }

    @Test
    fun `a paint drag gives one stroke, when the finger lifts, from where it landed`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 205f, 305f, 0)
        gestures.move(1, 255f, 305f, 200)
        gestures.move(1, 205f, 305f, 300)
        assertEquals(emptyList<String>(), events)
        assertEquals(6, gestures.stroke!!.tiles().size)
        gestures.up(1, 400)
        assertEquals(listOf("stroke"), events)
        assertArrayEquals(IntArray(6) { tile(20 + it, 30) }, strokes.single())
        assertNull(gestures.stroke)
        assertEquals(50f, camera.view!!.x)
    }

    @Test
    fun `a cancelled gesture paints nothing`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 205f, 305f, 0)
        gestures.move(1, 255f, 305f, 200)
        gestures.cancel()
        assertNull(gestures.stroke)
        gestures.up(1, 300)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a stroke ends when a world of another size opens`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 205f, 305f, 0)
        gestures.move(1, 255f, 305f, 200)
        camera.world(50)
        gestures.move(1, 300f, 305f, 300)
        gestures.up(1, 400)
        assertEquals(emptyList<String>(), events)
    }

    // Two fingers (T-UI-2: a pinch never paints)

    @ParameterizedTest
    @ValueSource(longs = [0, 1, 80, 149, 150])
    fun `a second finger within 150 ms cancels the stroke`(later: Long) {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 400f, 500f, 1_000)
        if (later > 0) gestures.move(1, 360f, 500f, 1_000 + later)
        gestures.down(2, 600f, 500f, 1_000 + later)
        assertNull(gestures.stroke)
        gestures.track(1, 300f, 500f)
        gestures.track(2, 700f, 500f)
        gestures.moved(1_400)
        assertTrue(scale > 10f)
        gestures.up(2, 1_500)
        gestures.move(1, 100f, 100f, 1_600)
        gestures.up(1, 1_700)
        gestures.timeReached(9_000)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a slow pinch does not paint either while the first finger rests`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 400f, 500f, 0)
        gestures.down(2, 600f, 500f, 350)
        gestures.move(2, 800f, 500f, 500)
        gestures.up(1, 600)
        gestures.up(2, 600)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a stroke that was under way is kept when a second finger lands later`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 205f, 305f, 0)
        gestures.move(1, 255f, 305f, 100)
        gestures.down(2, 800f, 800f, 151)
        gestures.track(1, 305f, 305f)
        gestures.track(2, 900f, 900f)
        gestures.moved(200)
        assertEquals(emptyList<String>(), events)
        gestures.up(1, 300)
        gestures.up(2, 400)
        assertEquals(listOf("stroke"), events)
        assertEquals(6, strokes.single().size) // nothing was added after the second finger
    }

    @ParameterizedTest
    @EnumSource(MapTool::class)
    fun `two fingers move the map and a pinch zooms, with every tool`(tool: MapTool) {
        gestures.tool = tool
        gestures.down(1, 400f, 500f, 0)
        gestures.down(2, 600f, 500f, 20)
        gestures.track(1, 500f, 600f)
        gestures.track(2, 700f, 600f)
        gestures.moved(100)
        assertEquals(10f, scale, 0.001f)
        assertEquals(40f, camera.view!!.x, 0.001f)
        assertEquals(40f, camera.view!!.y, 0.001f)

        val spot = camera.tileAt(600f, 600f)
        gestures.track(1, 400f, 600f)
        gestures.track(2, 800f, 600f)
        gestures.moved(200)
        assertEquals(20f, scale, 0.001f)
        assertEquals(spot, camera.tileAt(600f, 600f))
    }

    @Test
    fun `moving two fingers together at the closest zoom does not zoom out`() {
        camera.zoomAt(100f, 500f, 500f)
        gestures.down(1, 400f, 500f, 0)
        gestures.down(2, 600f, 500f, 0)
        for (i in 1..50) {
            gestures.track(1, 400f - i, 500f)
            gestures.track(2, 600f - i, 500f)
            gestures.moved(10L * i)
        }
        assertEquals(96f, scale)
    }

    @Test
    fun `the finger that stays after a pinch moves the map without a jump`() {
        gestures.down(1, 400f, 500f, 0)
        gestures.down(2, 600f, 500f, 0)
        gestures.up(2, 100)
        val before = camera.view!!.x
        gestures.move(1, 410f, 500f, 200)
        assertEquals(before - 1f, camera.view!!.x, 0.001f)
    }

    // Mouse

    @Test
    fun `a right drag moves the map with the paint tool and never taps`() {
        gestures.tool = MapTool.PAINT
        gestures.down(1, 500f, 500f, 0, mover = true)
        gestures.move(1, 505f, 500f, 100)
        assertEquals(49.5f, camera.view!!.x, 0.001f)
        gestures.up(1, 1_000)
        gestures.down(1, 500f, 500f, 2_000, mover = true)
        assertNull(gestures.deadline)
        gestures.up(1, 2_050)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a finger that was never seen landing is ignored`() {
        gestures.move(9, 1f, 1f, 0)
        gestures.up(9, 10)
        assertEquals(emptyList<String>(), events)
        assertNotNull(camera.view)
    }
}
