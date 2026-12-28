package game.perpetual.app.map

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SiteType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AtlasTest {
    private val atlas = placeholderAtlas()

    private fun cell(cell: Int): List<Int> {
        val x = cell % AtlasLayout.COLUMNS * AtlasLayout.CELL
        val y = cell / AtlasLayout.COLUMNS * AtlasLayout.CELL
        return List(AtlasLayout.CELL * AtlasLayout.CELL) {
            atlas[(y + it / AtlasLayout.CELL) * AtlasLayout.SIZE + x + it % AtlasLayout.CELL]
        }
    }

    private val sites = SiteType.entries.map { AtlasLayout.site(it.ordinal) }
    private val animals = List(Limits.MAX_ANIMAL_SPECIES) { AtlasLayout.animal(it) }
    private val animalDots = List(Limits.MAX_ANIMAL_SPECIES) { AtlasLayout.animalDot(it) }
    private val people = List(16) { AtlasLayout.person(it) }
    private val dots = List(16) { AtlasLayout.personDot(it) }

    @Test
    fun `every picture has a place of its own`() {
        val all = sites + AtlasLayout.FLOOD + AtlasLayout.FIRE + AtlasLayout.DETAIL + animals + animalDots + people + dots
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { it in 0 until AtlasLayout.COLUMNS * AtlasLayout.COLUMNS })
        assertEquals(1024, AtlasLayout.SIZE)
    }

    @Test
    fun `there is a placeholder for everything but an empty site`() {
        assertTrue(cell(AtlasLayout.site(SiteType.NONE.ordinal)).all { it == 0 })
        val drawn = sites.drop(1) + AtlasLayout.FLOOD + AtlasLayout.FIRE + AtlasLayout.DETAIL + animals + animalDots + people + dots
        for (c in drawn) assertTrue(cell(c).any { it ushr 24 == 0xFF }, "cell $c is empty")
        assertEquals(sites.size, sites.map { cell(it) }.toSet().size)
    }

    @Test
    fun `what a person is can be told without colour`() {
        // Dark or light or clear, which every kind of colour blindness leaves
        fun shape(cell: Int) = cell(cell).map { if (it ushr 24 == 0) 0 else 1 + ((it shr 8 and 0xFF) / 86) }
        assertEquals(16, people.map(::shape).toSet().size)
        assertEquals(16, dots.map(::shape).toSet().size)
    }

    @Test
    fun `the ground pattern leaves the average colour as it is`() {
        val greens = List(64) { cell(AtlasLayout.DETAIL)[it / 8 * AtlasLayout.CELL + it % 8] shr 8 and 0xFF }
        assertEquals(128.0, greens.average(), 2.0)
        assertFalse(greens.toSet().size == 1)
    }

    @Test
    fun `small tiles use a small copy of the picture`() {
        assertEquals(listOf(0, 0, 0, 1, 1, 2, 2, 3, 3), listOf(96f, 16f, 9f, 8f, 5f, 4f, 3f, 2f, 1f).map(AtlasLayout::level))
    }

    @Test
    fun `sprites from 6 pixels a tile, dots from 3, a tint below`() {
        assertEquals(
            listOf(Detail.SPRITES, Detail.SPRITES, Detail.DOTS, Detail.DOTS, Detail.TINT, Detail.TINT),
            listOf(96f, 6f, 5.99f, 3f, 2.99f, 2f).map(Detail::at),
        )
    }
}
