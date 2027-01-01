package game.perpetual.core.nature

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tol
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.biomass
import game.perpetual.core.world.fill
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlantGrowthTest {
    /** The mean biomass of [species] on the rows that grow on this day, after that day. */
    private fun SimState.meanAfterADay(species: Int): Double {
        val rows = (tick % 10 until world.side step 10).toList()
        live(1, makeContext(state = this))
        return rows.flatMap { y -> List(world.side) { biomass(species, tile(it, y)) } }.average()
    }

    /** Loam: fertility 0.7, wet enough, and carbon dioxide 4 gives a factor of 1. */
    private val loam = 0.7

    @Test
    fun `below what the ground can carry a plant grows by the formula`() {
        val s = natureState(64) { growAll(GRASS, 40) }
        assertEquals(40 + 0.25 * loam * 40 * (1 - 40 / (100 * loam)), s.meanAfterADay(GRASS), 0.15)
    }

    @Test
    fun `above it every plant on the tile shrinks by a twentieth`() {
        val s = natureState(64) {
            growAll(GRASS, 60)
            growAll(BERRY, 40)
        }
        assertEquals(57.0, s.meanAfterADay(GRASS), 0.15)
        assertEquals(38.0, (0 until 64).map { s.biomass(BERRY, s.tile(it, 0)) }.average(), 0.3)
    }

    @Test
    fun `each tile grows once in ten days`() {
        val s = natureState(20) { growAll(GRASS, 80) }
        s.live(3, makeContext())
        val changed = (0 until 20).filter { y -> (0 until 20).any { s.biomass(GRASS, s.tile(it, y)) != 80 } }
        assertEquals(listOf(0, 1, 2, 10, 11, 12), changed)
    }

    @Test
    fun `outside its warmth a plant grows less, and two points out it only shrinks`() {
        fun withRange(max: Float) = natureState(64) {
            world.airBase = world.airBase.copy(warmth = 5f)
            world.air = world.airBase
            plantSpecies[GRASS].tolerance[Tol.WARMTH_MAX.ordinal] = max
            plantSpecies[GRASS].tolerance[Tol.WARMTH_MIN.ordinal] = 0f
            growAll(GRASS, 20)
        }.meanAfterADay(GRASS)
        // The middle rows have 6 and the edges 4, so 7 suits all and 2 is two points or more too low for all
        val inside = withRange(7f)
        assertTrue(inside > 21, "$inside")
        assertTrue(withRange(4.5f) in 19.0..inside)
        assertEquals(19.0, withRange(1.9f), 0.15)
    }

    @Test
    fun `poison above what a plant bears holds it back like the wrong warmth`() {
        fun with(poisonMax: Float) = natureState(64) {
            fill(addMaterial(fertility = 10f, poison = 4f))
            plantSpecies[GRASS].tolerance[Tol.POISON_MAX.ordinal] = poisonMax
            growAll(GRASS, 20)
        }.meanAfterADay(GRASS)
        assertTrue(with(4f) > with(3f) + 0.5)
        assertEquals(19.0, with(2f), 0.15)
    }

    @Test
    fun `dry scrub needs less water than the rest`() {
        fun on(species: Int) = natureState(64) {
            world.moisture.fill(20)
            plantSpecies[species].tolerance[Tol.WARMTH_MIN.ordinal] = 0f
            growAll(species, 20)
        }.meanAfterADay(species)
        assertEquals(20 + 0.06 * loam * 20 * (1 - 20 / (100 * loam)), on(SCRUB), 0.15)
        val dry = loam * 20 / 50
        assertEquals(20 + 0.25 * dry * 20 * (1 - 20 / (100 * dry)), on(GRASS), 0.15)
    }

    @Test
    fun `a plant dies away where it cannot live`() {
        val s = natureState(20) {
            lakeRow(5)
            grow(REED, tile(3, 4), 90)
            grow(REED, tile(3, 12), 90)
            grow(WEED, tile(3, 12), 40)
        }
        s.live(1500, makeContext())
        assertTrue(s.biomass(REED, s.tile(3, 4)) > 20)
        assertEquals(0, s.biomass(REED, s.tile(3, 12)))
        assertEquals(0, s.biomass(WEED, s.tile(3, 12)))
    }

    @Test
    fun `a well grown plant spreads to its neighbours and no farther than it can live`() {
        val s = natureState(20) {
            lakeRow(10)
            grow(BERRY, tile(5, 5), 60)
            grow(WEED, tile(5, 10), 60)
            grow(REED, tile(5, 9), 60)
        }
        val ctx = makeContext()
        s.live(1200, ctx)
        val tiles = 0 until s.world.tiles
        assertTrue(tiles.count { s.biomass(BERRY, it) > 0 } > 3)
        assertTrue(tiles.count { s.biomass(WEED, it) > 0 } > 3)
        assertTrue(tiles.count { s.biomass(REED, it) > 0 } > 3)
        assertTrue(tiles.none { it / 20 == 10 && s.biomass(BERRY, it) > 0 })
        assertTrue(tiles.none { it / 20 != 10 && s.biomass(WEED, it) > 0 })
        assertTrue(tiles.none { it / 20 !in listOf(9, 11) && s.biomass(REED, it) > 0 })
        assertTrue(ctx.saw(Phenomenon.SEED_SPROUTING))
    }

    @Test
    fun `T-KNO-7 seedSprouting is for plants that can be eaten`() {
        val ctx = makeContext()
        natureState(20) { grow(SCRUB, tile(5, 5), 60) }.live(1200, ctx)
        assertFalse(ctx.saw(Phenomenon.SEED_SPROUTING))
    }

    @Test
    fun `a species that dies out is told of once`() {
        val s = natureState(20) {
            growAll(GRASS, 30)
            grow(BERRY, tile(3, 3), 50)
        }
        val ctx = makeContext(state = s)
        val system = natureSystem()
        s.live(31, ctx, system)
        assertTrue(s.plantSpecies[GRASS].alive && s.plantSpecies[BERRY].alive)
        assertFalse(s.plantSpecies[PALM].alive)
        assertTrue(ctx.events.isEmpty())

        for (t in 0 until s.world.tiles) s.grow(BERRY, t, 0)
        s.live(40, ctx, system)
        // As after a load: a new system on the same state
        s.live(60, ctx, natureSystem())
        val event = ctx.events.single()
        assertEquals(EventKind.EXTINCTION, event.kind)
        assertEquals(BERRY, event.other)
        assertEquals(s.plantSpecies[BERRY].name, event.tag)
        assertEquals(-1, event.actor)
        assertTrue(event.keep)
        assertFalse(s.plantSpecies[BERRY].alive)

        s.grow(BERRY, s.tile(3, 3), 50)
        s.live(31, ctx, system)
        assertTrue(s.plantSpecies[BERRY].alive)
    }

    @Test
    fun `plants of a region slowly get used to its warmth, and to no more than two points`() {
        // Row 24 of 48 has 9.5 in the middle of the year's swing; palms are shifted down where it is colder than they like
        val s = natureState(48) {
            setAir { copy(warmth = 6f) }
            plantSpecies[GRASS].tolerance[Tol.WARMTH_MIN.ordinal] = 9.9f
            plantSpecies[GRASS].tolerance[Tol.WARMTH_MAX.ordinal] = 10f
            growAll(GRASS, 100)
        }
        val ctx = makeContext()
        fun shift() = s.plantShift[4 * 24 * 2 + GRASS * 2]
        s.live(365, ctx) { s.growAll(GRASS, 100) }
        assertEquals(-0.02f, shift(), 0.002f)
        assertEquals(0f, s.plantShift[4 * 24 * 2 + PALM * 2])
        s.plantShift[4 * 24 * 2 + GRASS * 2] = -1.999f
        s.live(100, ctx) { s.growAll(GRASS, 100) }
        assertEquals(-2f, shift())
    }

    @Test
    fun `plants of a region slowly get used to poison`() {
        val s = natureState(32) {
            fill(addMaterial(poison = 6f))
            growAll(GRASS, 100)
        }
        s.live(365, makeContext()) { s.growAll(GRASS, 100) }
        assertEquals(0.02f, s.plantShift[GRASS * 2 + 1], 0.002f)
        assertEquals(0f, s.plantShift[GRASS * 2])
    }
}
