package game.perpetual.core.nature

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.biomass
import game.perpetual.core.world.grow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SetPlantsTest {
    /** Rows 4 and 5 are a lake; the shore is rows 3 and 6. */
    private val s = natureState {
        lakeRow(4)
        lakeRow(5)
    }

    private fun set(species: Int, biomass: Int, vararg tiles: TileIndex) = setPlants(s, Command.SetPlants(tiles, species, biomass))

    private fun column(x: Int) = IntArray(16) { s.tile(x, it) }

    private fun SimState.rowsWith(species: Int, x: Int) = (0 until 16).filter { biomass(species, tile(x, it)) > 0 }

    @Test
    fun `a plant is set on the tiles that suit it and the others are skipped`() {
        assertEquals(CommandResult.Ok(), set(GRASS, 70, *column(1)))
        assertEquals((0..15) - (4..5), s.rowsWith(GRASS, 1))
        assertEquals(70, s.biomass(GRASS, s.tile(1, 3)))
        assertEquals(CommandResult.Ok(), set(REED, 100, *column(2)))
        assertEquals(listOf(3, 6), s.rowsWith(REED, 2))
        assertEquals(CommandResult.Ok(), set(WEED, 1, *column(3)))
        assertEquals(listOf(4, 5), s.rowsWith(WEED, 3))
    }

    @Test
    fun `biomass 0 clears one species and leaves the rest`() {
        set(GRASS, 70, *column(1))
        set(BERRY, 20, *column(1))
        assertEquals(CommandResult.Ok(), set(GRASS, 0, *column(1).copyOf(10)))
        assertEquals((10..15).toList(), s.rowsWith(GRASS, 1))
        assertEquals(14, s.rowsWith(BERRY, 1).size)
        // Also where it no longer belongs, as a reed that the water has left
        s.grow(REED, s.tile(1, 12), 30)
        assertEquals(CommandResult.Ok(), set(REED, 0, s.tile(1, 12)))
        assertEquals(0, s.biomass(REED, s.tile(1, 12)))
    }

    @Test
    fun `the eraser clears every plant on land, shore and water`() {
        for (species in listOf(GRASS, BERRY, REED, WEED)) set(species, 40, *column(1), *column(2))
        assertEquals(CommandResult.Ok(), set(-1, 0, *column(1)))
        assertEquals(0, column(1).sumOf { t -> (0 until 24).sumOf { s.biomass(it, t) } })
        assertEquals(14, s.rowsWith(GRASS, 2).size)
        assertEquals(CommandResult.Ok(), set(-1, 0, s.tile(1, 4)), "nothing there is no reason to refuse")
    }

    @Test
    fun `refusals change nothing`() {
        s.growAll(GRASS, 5)
        val before = stateHash(s)
        fun refused(reason: Refusal, result: CommandResult) = assertEquals(CommandResult.Refused(reason), result)
        refused(Refusal.UNKNOWN_SPECIES, set(13, 10, 0))
        refused(Refusal.UNKNOWN_SPECIES, set(-1, 10, 0))
        refused(Refusal.UNKNOWN_SPECIES, set(-2, 0, 0))
        refused(Refusal.WRONG_HABITAT, set(GRASS, 10, s.tile(1, 4), s.tile(2, 5)))
        refused(Refusal.WRONG_HABITAT, set(WEED, 10, s.tile(1, 1)))
        refused(Refusal.WRONG_HABITAT, set(REED, 10, s.tile(1, 1)))
        refused(Refusal.VALUE_OUT_OF_RANGE, set(GRASS, 101, 0))
        refused(Refusal.VALUE_OUT_OF_RANGE, set(GRASS, -1, 0))
        refused(Refusal.OUT_OF_MAP, set(GRASS, 10, 0, 256))
        refused(Refusal.OUT_OF_MAP, set(-1, 0, -1))
        refused(Refusal.EMPTY_SELECTION, set(GRASS, 10))
        assertEquals(before, stateHash(s))
    }
}
