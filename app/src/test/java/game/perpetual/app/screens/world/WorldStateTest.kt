package game.perpetual.app.screens.world

import game.perpetual.app.map.MapTool
import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WorldStats
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WorldStateTest {
    @Test
    fun `back closes the sheet, then the menu, then the tool, then leaves`() {
        assertEquals(BackStep.CLOSE_INSPECTOR, backStep(inspecting = true, menuOpen = true, tool = ToolChoice.PAINT))
        assertEquals(BackStep.CLOSE_MENU, backStep(inspecting = false, menuOpen = true, tool = ToolChoice.PAINT))
        assertEquals(BackStep.CLOSE_TOOL, backStep(inspecting = false, menuOpen = false, tool = ToolChoice.PAINT))
        assertEquals(BackStep.LEAVE, backStep(inspecting = false, menuOpen = false, tool = ToolChoice.LOOK))
    }

    @Test
    fun `an extra tool brings its map tool`() {
        val extras = listOf(ExtraTool(0, MapTool.PLACE, { _, _ -> }, { _, _ -> }))
        assertEquals(MapTool.LOOK, ToolChoice.LOOK.mapTool(extras))
        assertEquals(MapTool.PAINT, ToolChoice.PAINT.mapTool(extras))
        assertEquals(MapTool.PLACE, ToolChoice(0).mapTool(extras))
        // A tool that is no longer offered falls back to looking
        assertEquals(MapTool.LOOK, ToolChoice(3).mapTool(extras))
    }

    @Test
    fun `the real rate shows when below the chosen one`() {
        assertFalse(showRate(Speed.PAUSED, 0f))
        assertFalse(showRate(Speed.WEEK, 7f))
        assertFalse(showRate(Speed.WEEK, 6.8f))
        assertTrue(showRate(Speed.MONTH, 18f))
        assertTrue(showRate(Speed.MAX, 500f))
    }

    @Test
    fun `the head line is copied out of the snapshot`() {
        val s = Snapshot(4)
        s.tick = 800
        s.ticksPerSecond = 18f
        s.stats = WorldStats(4102, 0, 2, 0, 11_300, 0, 0)
        val news = SimEvent(1, EventKind.WORLD_EMPTY)
        s.news = listOf(SimEvent(0, EventKind.EXTINCTION), news)
        assertEquals(Hud(800, 4102, 2, 11_300, 18f, news), hudOf(s))
        assertNull(hudOf(null))
    }

    @Test
    fun `only news that arrives while looking is shown`() {
        val tracker = NewsTracker()
        val old = SimEvent(1, EventKind.EXTINCTION)
        val new = SimEvent(2, EventKind.EPIDEMIC)
        assertNull(tracker.see(old))
        assertNull(tracker.see(old))
        assertEquals(new, tracker.see(new))
        assertNull(tracker.see(new))
    }

    @Test
    fun `news of a world that had none is shown`() {
        val tracker = NewsTracker()
        val first = SimEvent(1, EventKind.EXTINCTION)
        assertNull(tracker.see(null))
        assertEquals(first, tracker.see(first))
    }

    @Test
    fun `the brush is a circle cut at the edges`() {
        assertArrayEquals(intArrayOf(5), brushTiles(5, 0, 4))
        assertArrayEquals(intArrayOf(1, 4, 5, 6, 9), brushTiles(5, 1, 4))
        assertArrayEquals(intArrayOf(0, 1, 4), brushTiles(0, 1, 4))
        assertEquals(197, brushTiles(64 * 128 + 64, 8, 128).size)
    }

    @Test
    fun `the layout follows the window`() {
        assertEquals(WorldLayout.PHONE, layoutFor(360, 800))
        assertEquals(WorldLayout.SIDEWAYS, layoutFor(800, 360))
        assertEquals(WorldLayout.MEDIUM, layoutFor(700, 900))
        assertEquals(WorldLayout.WIDE, layoutFor(1200, 800))
        // A short window that is not wider than high has no room for a sheet beside the map
        assertEquals(WorldLayout.PHONE, layoutFor(360, 520))
        assertEquals(WorldLayout.PHONE, layoutFor(400, 400))
        assertEquals(WorldLayout.SIDEWAYS, layoutFor(640, 360))
    }
}
