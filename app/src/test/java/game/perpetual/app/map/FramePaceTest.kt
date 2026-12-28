package game.perpetual.app.map

import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldStats
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FramePaceTest {
    private val second = 1_000_000_000L

    /** How often it draws in one second of a screen with [hertz], if there is something new for every frame. */
    private fun drawsInASecond(hertz: Int, cap: Int): Int {
        val pace = FramePace()
        return (0 until hertz).count { pace.draw(second + it * second / hertz, cap, changed = true, blendEnds = 0) }
    }

    @Test
    fun `a still view draws nothing`() {
        val pace = FramePace()
        assertTrue(pace.draw(second, 60, changed = true, blendEnds = 0))
        for (i in 2L..100) assertFalse(pace.draw(i * second, 60, changed = false, blendEnds = 0))
        assertFalse(pace.busy(100 * second))
    }

    @Test
    fun `the frame cap holds on every screen`() {
        assertEquals(60, drawsInASecond(hertz = 60, cap = 60))
        assertEquals(60, drawsInASecond(hertz = 120, cap = 60))
        assertEquals(30, drawsInASecond(hertz = 60, cap = 30))
        assertEquals(30, drawsInASecond(hertz = 120, cap = 30))
        assertTrue(drawsInASecond(hertz = 90, cap = 60) <= 60)
    }

    @Test
    fun `a change that came too early for the cap is drawn later`() {
        val pace = FramePace()
        pace.draw(second, 30, changed = true, blendEnds = 0)
        assertFalse(pace.draw(second + second / 60, 30, changed = true, blendEnds = 0))
        assertTrue(pace.busy(second + second / 60))
        assertTrue(pace.draw(second + second / 30, 30, changed = false, blendEnds = 0))
    }

    @Test
    fun `it draws while creatures move between two days and once more at the end`() {
        val pace = FramePace()
        val ends = second + second / 2
        val draws = (0..60).filter { pace.draw(second + it * second / 60, 60, changed = it == 0, blendEnds = ends) }
        assertEquals((0..30).toList(), draws)
    }

    @Test
    fun `it looks at every frame for a moment after a change`() {
        val pace = FramePace()
        pace.draw(second, 60, changed = true, blendEnds = 0)
        assertTrue(pace.busy(second + second / 20))
        assertFalse(pace.busy(second + second / 5))
    }

    @Test
    fun `a snapshot is new when it is another one or was filled again`() {
        val seen = Seen()
        val a = Snapshot(8)
        val b = Snapshot(8)
        assertTrue(seen.isNew(a))
        assertFalse(seen.isNew(a))
        assertTrue(seen.isNew(b))
        assertTrue(seen.isNew(a))
        a.tick = 5
        assertTrue(seen.isNew(a))
        a.stats = WorldStats(1, 0, 0, 0, 0, 0, 0)
        assertTrue(seen.isNew(a))
        assertFalse(seen.isNew(a))
        seen.forget()
        assertTrue(seen.isNew(a))
        assertTrue(seen.isNew(null))
        assertFalse(seen.isNew(null))
    }
}
