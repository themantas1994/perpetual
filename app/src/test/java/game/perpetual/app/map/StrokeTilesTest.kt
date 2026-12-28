package game.perpetual.app.map

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrokeTilesTest {
    private fun stroke(vararg points: Pair<Float, Float>, radius: Int, side: Int = 32) = StrokeTiles(side).apply {
        points.toList().zipWithNext { (x0, y0), (x1, y1) -> line(x0, y0, x1, y1, radius) }
    }

    @Test
    fun `radius 0 is one tile`() {
        assertArrayEquals(intArrayOf(5 * 32 + 4), stroke(4.9f to 5.1f, 4.9f to 5.1f, radius = 0).tiles())
    }

    @Test
    fun `the brush is a circle of every radius`() {
        for (radius in 0..8) {
            val expected = (0 until 32 * 32).filter {
                (it % 32 - 16).let { x -> x * x } + (it / 32 - 16).let { y -> y * y } <=
                    radius * radius
            }
            assertArrayEquals(expected.toIntArray(), stroke(16.5f to 16.5f, 16.5f to 16.5f, radius = radius).tiles(), "radius $radius")
        }
    }

    @Test
    fun `a fast stroke has no gaps and each tile once`() {
        val tiles = stroke(2.5f to 3.5f, 28.5f to 14.5f, 2.5f to 3.5f, radius = 0).tiles()
        assertEquals(27, tiles.size)
        assertEquals(tiles.size, tiles.toSet().size)
        val byColumn = tiles.sortedBy { it % 32 }
        byColumn.zipWithNext { a, b ->
            assertEquals(1, b % 32 - a % 32)
            assertTrue(b / 32 - a / 32 in 0..1)
        }
    }

    @Test
    fun `tiles outside the map are left out`() {
        assertArrayEquals(intArrayOf(0, 1, 2, 32, 33, 64), stroke(0.5f to 0.5f, 0.5f to 0.5f, radius = 2).tiles())
        assertEquals(0, stroke(-9f to 4f, -9f to 20f, radius = 3).tiles().size)
        // -0.5 is outside, not tile 0
        assertEquals(0, stroke(-0.5f to 4f, -0.5f to 4f, radius = 0).tiles().size)
    }

    @Test
    fun `the version changes only when a tile was added`() {
        val s = stroke(4f to 4f, 6f to 4f, radius = 1)
        val before = s.version
        s.line(5f, 4f, 5f, 4f, 1)
        assertEquals(before, s.version)
        s.line(9f, 4f, 9f, 4f, 1)
        assertTrue(s.version != before)
    }
}
