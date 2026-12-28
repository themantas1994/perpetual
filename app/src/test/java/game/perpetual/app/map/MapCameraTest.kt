package game.perpetual.app.map

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MapCameraTest {
    /** A map of 100 tiles in a window of 1000 x 800 pixels, 10 pixels a tile, with the middle of the map in the middle. */
    private fun camera() = MapCamera().apply {
        world(100)
        resize(1000, 800)
    }

    private val MapCamera.scale get() = view!!.scale
    private val MapCamera.x get() = view!!.x
    private val MapCamera.y get() = view!!.y

    /** Runs the easing at 60 frames a second and returns the number of frames until it stopped. */
    private fun MapCamera.settle(): Int {
        var frame = 0
        while (moving) {
            advance(frame * 16_666_667L)
            check(++frame < 600) { "still moving after 10 seconds" }
        }
        return frame
    }

    @Test
    fun `at first the map covers the whole window around its middle`() {
        val c = camera()
        assertEquals(10f, c.scale)
        assertEquals(50 * 100 + 50, c.centre)
    }

    @Test
    fun `there is no view before both the world and the window are known`() {
        val c = MapCamera()
        assertNull(c.view)
        c.resize(1000, 800)
        assertNull(c.view)
        c.world(100)
        assertNotNull(c.view)
    }

    @Test
    fun `a place chosen before the world is known is where the camera starts`() {
        val c = MapCamera()
        c.goTo(7 * 100 + 3)
        assertEquals(7 * 100 + 3, c.centre)
        c.resize(1000, 800)
        c.world(100)
        assertEquals(7 * 100 + 3, c.centre)
        assertFalse(c.moving)
    }

    @Test
    fun `zoom stays between 2 and 96 pixels a tile`() {
        val c = camera()
        c.zoomAt(1000f, 500f, 400f)
        assertEquals(96f, c.scale)
        c.zoomAt(0.0001f, 500f, 400f)
        assertEquals(2f, c.scale)
    }

    @Test
    fun `a zoom keeps the spot under the fingers`() {
        val c = camera()
        val before = c.tileAt(705f, 305f)
        c.zoomAt(4f, 705f, 305f)
        assertEquals(40f, c.scale)
        assertEquals(before, c.tileAt(705f, 305f))
        assertEquals(65.375f, c.x, 0.001f) // the spot at x 70.5 is 205 pixels right of the middle, now 5.125 tiles
    }

    @Test
    fun `the map follows the finger`() {
        val c = camera()
        c.pan(100f, -50f)
        assertEquals(40f, c.x, 0.001f)
        assertEquals(55f, c.y, 0.001f)
    }

    @Test
    fun `the camera cannot leave the map but reaches every corner tile`() {
        val c = camera()
        c.pan(1e6f, 1e6f)
        assertEquals(0, c.centre)
        c.pan(-1e6f, -1e6f)
        assertEquals(100 * 100 - 1, c.centre)
    }

    @Test
    fun `a point outside the map is no tile`() {
        val c = camera()
        assertEquals(10 * 100, c.tileAt(0f, 0f))
        c.pan(1e6f, 0f)
        assertEquals(-1, c.tileAt(0f, 400f))
        assertEquals(-1, MapCamera().tileAt(5f, 5f))
    }

    @Test
    fun `goTo eases to the tile and stops`() {
        val c = camera()
        c.goTo(20 * 100 + 30)
        assertTrue(c.moving)
        c.advance(0)
        c.advance(16_666_667)
        assertTrue(c.x < 50f && c.x > 31f, "on the way, at ${c.x}")
        assertTrue(c.settle() in 10..90)
        assertEquals(20 * 100 + 30, c.centre)
        assertEquals(30.5f, c.x, 0.0001f)
    }

    @Test
    fun `goTo ignores a tile that the map does not have`() {
        val c = camera()
        c.goTo(100 * 100)
        c.goTo(-1)
        assertFalse(c.moving)
    }

    @Test
    fun `zoomBy eases around the middle and presses add up`() {
        val c = camera()
        c.zoomBy(2f)
        c.zoomBy(2f)
        assertEquals(10f, c.scale)
        c.settle()
        assertEquals(40f, c.scale, 0.001f)
        assertEquals(50 * 100 + 50, c.centre)
    }

    @Test
    fun `an eased zoom keeps its spot and does not lose a journey`() {
        val c = camera()
        val spot = c.tileAt(705f, 305f)
        c.zoomAt(2f, 705f, 305f, eased = true)
        c.settle()
        assertEquals(20f, c.scale, 0.001f)
        assertEquals(spot, c.tileAt(705f, 305f))
        c.goTo(505)
        c.zoomBy(0.5f)
        c.settle()
        assertEquals(505, c.centre)
        assertEquals(10f, c.scale, 0.001f)
    }

    @Test
    fun `a fling eases to a stop and a finger stops it at once`() {
        val c = camera()
        c.fling(-1000f, 0f)
        c.settle()
        assertTrue(c.x in 65f..90f, "ended at ${c.x}")
        assertEquals(50f, c.y)
        c.fling(1000f, 0f)
        c.hold()
        assertFalse(c.moving)
    }

    @Test
    fun `with reduced motion nothing eases`() {
        val c = camera()
        c.reduceMotion = true
        c.goTo(505)
        assertEquals(505, c.centre)
        c.zoomBy(2f)
        assertEquals(20f, c.scale)
        c.zoomAt(2f, 1f, 1f, eased = true)
        c.nudge(1f, 0f)
        c.fling(5000f, 0f)
        assertFalse(c.moving)
    }

    @Test
    fun `arrow keys move by an eighth of the shorter side and add up`() {
        val c = camera()
        c.nudge(1f, 0f)
        c.nudge(1f, -1f)
        c.settle()
        assertEquals(70f, c.x, 0.001f)
        assertEquals(40f, c.y, 0.001f)
    }

    @Test
    fun `a new window size keeps the place and the zoom`() {
        val c = camera()
        c.goTo(505)
        c.settle()
        c.zoomAt(3f, 500f, 400f)
        c.resize(800, 1000)
        assertEquals(505, c.centre)
        assertEquals(30f, c.scale)
    }

    @Test
    fun `a world of another size starts from its middle`() {
        val c = camera()
        c.goTo(0)
        c.world(200)
        assertEquals(100 * 200 + 100, c.centre)
        assertEquals(5f, c.scale)
        assertFalse(c.moving)
    }

    @Test
    fun `the view is a new object only when something changed`() {
        val c = camera()
        val before = c.view
        c.world(100)
        c.resize(1000, 800)
        c.advance(5)
        assertTrue(before === c.view)
        c.pan(1f, 0f)
        assertFalse(before === c.view)
    }
}
