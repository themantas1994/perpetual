package game.perpetual.core.world

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 2.8. Rain is 0 unless a test says otherwise, so no storm puts a fire out. */
class FireTest {
    private fun dryState(side: Int = 16, patch: SimState.() -> Unit = {}) = makeState(side) {
        setAir { copy(rain = 0f) }
        tick = 1
        patch()
    }

    private fun burning(s: SimState) = s.world.fireDays.count { it > 0 }

    private fun FakeContext.raised(p: Phenomenon) = signs.raised.filter { it.second == p.ordinal }.map { it.first }

    @Test
    fun `a fire goes out the day oxygen drops to 4`() {
        val s = dryState { fill(addMaterial(fuel = 6f)) }
        val ctx = makeContext(state = s)
        val tree = s.addPlant(woody = 9f)
        val t = s.tile(8, 8)
        s.grow(tree, t, 100)
        ignite(s, t, byPerson = true)
        s.pass(1, ctx)
        assertEquals(4, s.world.fireDays[t].toInt(), "9 of fuel burns 5 days")
        val left = s.biomass(tree, t)
        s.setAir { copy(oxygen = 4f) }
        s.pass(1, ctx)
        assertEquals(0, burning(s))
        assertEquals(0, s.world.litByPerson[t].toInt())
        assertEquals(left, s.biomass(tree, t), "no more plants burn")
    }

    @Test
    fun `a fire burns for its days, takes the plants and leaves ash`() {
        val s = dryState()
        val ctx = makeContext(state = s)
        val peat = s.addMaterial(fuel = 6f)
        val t = s.tile(8, 8)
        s.paint(peat, t)
        val grass = s.addPlant(woody = 0f)
        s.grow(grass, t, 100)
        s.world.fatigue[t] = 50
        ignite(s, t, byPerson = false)
        s.pass(1, ctx)
        assertEquals(40, s.biomass(grass, t))
        assertEquals(3, s.world.fireDays[t].toInt())
        assertEquals(50, s.world.fatigue[t].toInt())
        s.pass(3, ctx)
        assertEquals(0, s.world.fireDays[t].toInt())
        assertEquals(40, s.world.fatigue[t].toInt())
        assertTrue(s.biomass(grass, t) <= 5, "100 x 0.4 to the fourth is 2.56")
    }

    @Test
    fun `ash leaves a twentieth of a point of taint for each point of fuel`() {
        val s = dryState { fill(addMaterial(fuel = 6f)) }
        for (t in 0 until s.world.tiles) ignite(s, t, byPerson = true)
        s.pass(4, makeContext(state = s))
        val taint = s.world.taint.sumOf { it.toInt() }
        assertTrue(taint in 45..110, "256 x 0.3 is about 77, not $taint")
    }

    @Test
    fun `a fire that no person lit raises naturalFire, a person's does not`() {
        val s = dryState { fill(addMaterial(fuel = 2f)) }
        val ctx = makeContext(state = s)
        s.setAir { copy(oxygen = 5f) }
        ignite(s, s.tile(2, 2), byPerson = false)
        ignite(s, s.tile(12, 12), byPerson = true)
        s.pass(1, ctx)
        assertEquals(listOf(s.tile(2, 2)), ctx.raised(Phenomenon.NATURAL_FIRE).filter { it == s.tile(2, 2) || it == s.tile(12, 12) })
    }

    @Test
    fun `charred wood is left where wood burnt out, not where only the ground burnt`() {
        val s = dryState()
        val ctx = makeContext(state = s)
        val tree = s.addPlant(woody = 9f)
        s.grow(tree, s.tile(3, 3), 100)
        s.paint(s.addMaterial(fuel = 6f), s.tile(10, 10))
        ignite(s, s.tile(3, 3), byPerson = true)
        ignite(s, s.tile(10, 10), byPerson = true)
        s.pass(8, ctx)
        assertEquals(0, burning(s))
        assertEquals(listOf(s.tile(3, 3)), ctx.raised(Phenomenon.CHARRED_WOOD))
    }

    @Test
    fun `wood that a long fire burns to nothing still leaves charred wood`() {
        val s = dryState { fill(addMaterial(fuel = 10f)) }
        val tree = s.addPlant(woody = 9f)
        for (t in 0 until s.world.tiles) {
            s.grow(tree, t, 2)
            ignite(s, t, byPerson = true)
        }
        val ctx = makeContext(state = s)
        s.pass(6, ctx)
        assertEquals(0, burning(s))
        assertTrue((0 until s.world.tiles).count { s.biomass(tree, it) == 0 } > 200, "the wood is gone")
        assertEquals((0 until s.world.tiles).toSet(), ctx.raised(Phenomenon.CHARRED_WOOD).toSet())
    }

    @Test
    fun `fire takes 25 condition a day from a site, which is gone at 0`() {
        val s = dryState { fill(addMaterial(fuel = 10f)) }
        val t = s.tile(8, 8)
        s.build(SiteType.FIELD, t, condition = 40)
        s.world.tended[t] = 90
        ignite(s, t, byPerson = true)
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        assertEquals(15, s.world.siteCondition[t].toInt())
        assertEquals(SiteType.FIELD.ordinal, s.world.siteType[t].toInt())
        s.pass(1, ctx)
        assertEquals(SiteType.NONE.ordinal, s.world.siteType[t].toInt())
        assertEquals(0, s.world.siteLevel[t].toInt())
        assertEquals(0, s.world.siteCondition[t].toInt())
        assertEquals(0, s.world.tended[t].toInt())
    }

    @Test
    fun `fire takes 25 health from whoever stands in it`() {
        val s = dryState { fill(addMaterial(fuel = 6f)) }
        val t = s.tile(8, 8)
        s.makeHuman { tile[it] = t }
        s.makeHuman { tile[it] = s.tile(1, 1) }
        s.makeHuman { slot ->
            tile[slot] = t
            awayUntil[slot] = 1000
        }
        val deer = s.addAnimalSpecies()
        s.addAnimal(deer, t)
        s.addAnimal(deer, t, health = 10f)
        s.addAnimal(deer, s.tile(1, 1))
        ignite(s, t, byPerson = true)
        s.pass(1, makeContext(state = s))
        assertEquals(75f, s.humans.health[0])
        assertEquals(25f, s.humans.harm[DeathCause.ACCIDENT.ordinal])
        assertEquals(100f, s.humans.health[1])
        assertEquals(100f, s.humans.health[2], "off the world")
        assertEquals(75f, s.animals.health[0])
        assertEquals(0f, s.animals.health[1])
        assertEquals(100f, s.animals.health[2])
    }

    /** 256 fires that share no neighbour: 2048 chances to spread. */
    private fun spreadShare(moisture: Int, oxygen: Float, seed: Long): Pair<Float, Boolean> {
        val s = dryState(64) {
            fill(addMaterial(fuel = 10f))
            world.moisture.fill(moisture.toByte())
            setAir { copy(oxygen = oxygen) }
        }
        for (y in 1 until 64 step 4) for (x in 1 until 64 step 4) ignite(s, s.tile(x, y), byPerson = true)
        s.pass(1, makeContext(seed, s))
        val spread = burning(s) - 256
        assertEquals(burning(s), s.world.litByPerson.count { it.toInt() == 1 }, "a spreading fire passes on who lit it")
        return spread / 2048f to s.world.windy
    }

    @Test
    fun `fire spreads by fuel, oxygen and dryness, twice as fast in wind`() {
        val winds = HashSet<Boolean>()
        for (seed in 1L..40L) {
            val (share, windy) = spreadShare(moisture = 0, oxygen = 7f, seed)
            winds += windy
            assertEquals(if (windy) 0.32f else 0.16f, share, 0.04f, "seed $seed")
            if (winds.size == 2) break
        }
        assertEquals(2, winds.size, "one windy day and one still day in 40")
        val damp = spreadShare(moisture = 50, oxygen = 7f, seed = 1)
        assertEquals(if (damp.second) 0.16f else 0.08f, damp.first, 0.03f)
        assertEquals(0f, spreadShare(moisture = 100, oxygen = 7f, seed = 1).first)
        val rich = spreadShare(moisture = 0, oxygen = 10f, seed = 1)
        assertEquals(if (rich.second) 0.6f else 0.32f, rich.first, 0.04f, "never above 0.6")
    }

    @Test
    fun `fire reaches only the next tiles in a day, and passes over water and flood`() {
        val s = dryState {
            fill(addMaterial(fuel = 10f))
            setAir { copy(oxygen = 10f) }
        }
        val t = s.tile(8, 8)
        s.flow(s.addBody(), s.tile(7, 8))
        s.world.floodDays[s.tile(9, 8)] = 5
        ignite(s, t, byPerson = false)
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        for (other in 0 until s.world.tiles) {
            if (s.world.fireDays[other] == 0.toByte()) continue
            val dx = StrictMath.abs(other % 16 - 8)
            val dy = StrictMath.abs(other / 16 - 8)
            assertTrue(maxOf(dx, dy) <= 1, "tile $other is too far")
            assertEquals(0, s.world.litByPerson[other].toInt())
        }
        assertEquals(0, s.world.fireDays[s.tile(7, 8)].toInt())
        assertEquals(0, s.world.fireDays[s.tile(9, 8)].toInt())
    }
}
