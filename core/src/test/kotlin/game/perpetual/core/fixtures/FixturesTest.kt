package game.perpetual.core.fixtures

import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FixturesTest {
    @Test
    fun `makeState applies its patch`() {
        val s = makeState {
            tick = 40
            world.moisture[3] = 60
        }
        assertEquals(40, s.tick)
        assertEquals(60, s.world.moisture[3])
    }

    @Test
    fun `makeHuman adds healthy adults that can be told apart`() {
        val s = makeState()
        val ona = s.makeHuman()
        val tamu = s.makeHuman { slot ->
            sex[slot] = Sex.M.ordinal.toByte()
            traits[slot * 8 + Trait.CURIOSITY.ordinal] = 0.9f
        }

        assertEquals(2, s.humans.count)
        assertNotEquals(ona, tamu)
        assertNotEquals(s.humans.name[0], s.humans.name[1])
        assertEquals(100f, s.humans.health[s.humans.slotOf(ona)])
        assertEquals(0.9f, s.humans.traits[s.humans.slotOf(tamu) * 8 + Trait.CURIOSITY.ordinal])
        assertTrue(s.minds.containsKey(ona) && s.minds.containsKey(tamu))
        assertTrue(s.nextId > tamu)
    }

    @Test
    fun `makeContext gives seeded luck and fakes that a test can set`() {
        val ctx = makeContext(seed = 5)
        assertEquals(makeContext(seed = 5).rng(Stream.NATURE).nextLong(), ctx.rng(Stream.NATURE).nextLong())
        assertNotEquals(makeContext(seed = 6).rng(Stream.GOD).nextLong(), ctx.rng(Stream.GOD).nextLong())

        assertEquals(0, ctx.resources.mask(tile = 0, reach = 5))
        ctx.resources.distances[ResourceTag.WOOD] = 3
        assertEquals(tagMask(ResourceTag.WOOD), ctx.resources.mask(tile = 0, reach = 5))
        assertEquals(0, ctx.resources.mask(tile = 0, reach = 2))
        assertEquals(255, ctx.resources.distance(ResourceTag.TIN, tile = 0))

        val s = makeState()
        assertSame(s.events, makeContext(state = s).events)

        ctx.signs.raise(tile = 9, phenomenon = 2)
        assertEquals(listOf(9 to 2), ctx.signs.raised)
        assertEquals(0b100L, ctx.signs.near(tile = 9))
    }

    @Test
    fun `a sign lasts for the 30 days it was raised in and the next 30`() {
        val signs = makeContext().signs
        signs.raise(tile = 9, phenomenon = 2)
        signs.roll(tick = 30)
        signs.raise(tile = 9, phenomenon = 0)
        assertEquals(0b101L, signs.near(tile = 9))
        signs.roll(tick = 60)
        assertEquals(0b001L, signs.near(tile = 9))
        signs.roll(tick = 90)
        assertEquals(0L, signs.near(tile = 9))
    }
}
