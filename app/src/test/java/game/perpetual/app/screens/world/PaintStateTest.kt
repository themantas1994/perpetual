package game.perpetual.app.screens.world

import game.perpetual.app.screens.world.paint.PaintState
import game.perpetual.app.screens.world.paint.PaintTab
import game.perpetual.app.screens.world.paint.newWater
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.WaterKind
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PaintStateTest {
    private val tiles = intArrayOf(1, 2)

    @Test
    fun `a stroke of land is one Paint`() {
        val state = PaintState().apply { material = 3 }
        val c = state.command(tiles) as Command.Paint
        assertEquals(3, c.material)
        assertArrayEquals(tiles, c.tiles)
    }

    @Test
    fun `a stroke of water is one PaintWater, and body 0 removes`() {
        val state = PaintState().apply {
            tab = PaintTab.WATER
            body = 0
        }
        assertEquals(0, (state.command(tiles) as Command.PaintWater).body)
        state.body = 4
        assertEquals(4, (state.command(tiles) as Command.PaintWater).body)
    }

    @Test
    fun `a stroke of plants is one SetPlants, also when it erases them all`() {
        val state = PaintState().apply {
            tab = PaintTab.PLANTS
            plant = 2
            amount = 40
        }
        fun sent() = (state.command(tiles) as Command.SetPlants).run { species to biomass }
        assertEquals(2 to 40, sent())
        state.erase = true
        assertEquals(-1 to 0, sent())
    }

    @Test
    fun `while no water or plant is chosen a stroke is nothing`() {
        for (tab in listOf(PaintTab.WATER, PaintTab.PLANTS)) assertNull(PaintState().also { it.tab = tab }.command(tiles))
    }

    @Test
    fun `new water takes the defaults of its kind`() {
        val river = newWater(WaterKind.RIVER, "River 2")
        assertEquals(listOf(0f, 0f, 1f, 5f), listOf(river.salt, river.poison, river.acid, river.nourishment))
        val lake = newWater(WaterKind.LAKE, "Lake")
        assertEquals(listOf(0f, 0f, 1f, 6f), listOf(lake.salt, lake.poison, lake.acid, lake.nourishment))
        val sea = newWater(WaterKind.SEA, "Sea")
        assertEquals(listOf(8f, 0f, 1f, 6f), listOf(sea.salt, sea.poison, sea.acid, sea.nourishment))
        assertEquals(-1, sea.id)
    }
}
