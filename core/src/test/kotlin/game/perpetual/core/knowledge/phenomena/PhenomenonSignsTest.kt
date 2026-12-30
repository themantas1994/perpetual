package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The signs of spec 5.3: by block of 8 x 8, for this window of 30 days and the one before. */
class PhenomenonSignsTest {
    private val flood = Phenomenon.FLOOD.ordinal
    private val last = Phenomenon.POLLUTION.ordinal

    @Test
    fun `a sign is seen from its own block and the 8 around it, and no further`() {
        val s = makeState(side = 40)
        PhenomenonSigns(s).raise(s.tile(19, 23), flood)
        val seen = (0 until s.world.tiles).filter { PhenomenonSigns(s).near(it) != 0L }
        // The sign is in block 2, 2, so blocks 1 to 3 each way see it
        assertEquals((0 until s.world.tiles).filter { it % 40 in 8..31 && it / 40 in 8..31 }, seen)
        assertEquals(1L shl flood, PhenomenonSigns(s).near(s.tile(8, 31)))
    }

    @Test
    fun `the edges of the map do not wrap round`() {
        val s = makeState(side = 32)
        val signs = PhenomenonSigns(s)
        signs.raise(s.tile(31, 5), flood)
        signs.raise(s.tile(0, 31), last)
        assertEquals(0L, signs.near(s.tile(0, 8)))
        assertEquals(1L shl flood, signs.near(s.tile(24, 0)))
        assertEquals(1L shl last, signs.near(s.tile(15, 16)))
    }

    @Test
    fun `signs last for their window and the next`() {
        val s = makeState()
        val signs = PhenomenonSigns(s)
        signs.raise(0, flood)
        signs.roll(30)
        signs.raise(0, last)
        assertEquals((1L shl flood) or (1L shl last), signs.near(0))
        signs.roll(60)
        assertEquals(1L shl last, signs.near(0))
        signs.roll(90)
        assertEquals(0L, signs.near(0))
    }

    @Test
    fun `every sign is kept in the state, so a loaded world goes on with them`() {
        val s = makeState()
        for (p in Phenomenon.entries) PhenomenonSigns(s).raise(3, p.ordinal)
        assertEquals((1L shl 56) - 1, s.signs[0])
        assertTrue(s.signs.drop(1).all { it == 0L })
    }
}
