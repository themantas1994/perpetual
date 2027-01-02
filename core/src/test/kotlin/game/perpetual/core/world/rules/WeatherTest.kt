package game.perpetual.core.world

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Floods, droughts, storms and wind (spec 2.6, 2.7 and the STORM of 8.2). */
class WeatherTest {
    private fun state(rain: Float, patch: SimState.() -> Unit = {}) = makeState {
        setAir { copy(rain = rain) }
        tick = 1
        patch()
    }

    private fun FakeContext.raised(p: Phenomenon) = signs.raised.filter { it.second == p.ordinal }.map { it.first }

    private fun SimState.flooded() = (0 until world.tiles).filter { world.floodDays[it] > 0 }.toSet()

    private fun SimState.row(y: Int) = (0 until world.side).map { tile(it, y) }.toSet()

    @Test
    fun `at rain 10 the land beside a river floods within a year, on 20 of 20 seeds`() {
        for (seed in 1L..20L) {
            val s = state(rain = 10f) { flowRow(addBody(WaterKind.RIVER), 8) }
            val ctx = makeContext(seed, s)
            var beside = false
            s.pass(365, ctx) { beside = beside || (s.row(7) + s.row(9)).any { s.world.floodDays[it] > 0 } }
            assertTrue(beside, "seed $seed")
        }
    }

    @Test
    fun `at rain 0 no lightning lights a fire in 5 years, at rain 5 it does`() {
        fun fires(rain: Float): Int {
            val s = state(rain) { fill(addMaterial(fuel = 5f)) }
            var fires = 0
            s.pass(5 * 365, makeContext(3, s)) { fires += s.world.fireDays.count { it > 0 } }
            return fires
        }
        assertEquals(0, fires(rain = 0f))
        assertNotEquals(0, fires(rain = 5f))
    }

    /** The land under the first flood of a map with one body along row 8. */
    private fun firstFlood(kind: WaterKind, rain: Float): Pair<SimState, Set<Int>> {
        val s = state(rain) { flowRow(addBody(kind), 8) }
        val ctx = makeContext(1, s)
        repeat(3 * 365) {
            s.pass(1, ctx)
            if (s.flooded().isNotEmpty()) return s to s.flooded()
        }
        return s to emptySet()
    }

    @Test
    fun `a flood reaches 1 tile from the water, 2 tiles when rain is 8 or more`() {
        val (s, near) = firstFlood(WaterKind.RIVER, rain = 7f)
        assertEquals(s.row(7) + s.row(9), near)
        val (_, far) = firstFlood(WaterKind.RIVER, rain = 8f)
        assertEquals(s.row(6) + s.row(7) + s.row(9) + s.row(10), far)
        assertFalse(firstFlood(WaterKind.LAKE, rain = 8f).second.isEmpty())
        assertTrue(firstFlood(WaterKind.SEA, rain = 10f).second.isEmpty())
        assertTrue(firstFlood(WaterKind.RIVER, rain = 4f).second.isEmpty())
    }

    @Test
    fun `a flood floods a stretch of 20 body tiles`() {
        val s = makeState(64) {
            setAir { copy(rain = 7f) }
            tick = 1
            flowRow(addBody(), 30)
        }
        val ctx = makeContext(1, s)
        var tiles = emptySet<Int>()
        repeat(3 * 365) {
            if (tiles.isEmpty()) {
                s.pass(1, ctx)
                tiles = (0 until s.world.tiles).filter { s.world.floodDays[it] > 0 }.toSet()
            }
        }
        val columns = tiles.map { it % 64 }.toSortedSet()
        assertTrue(columns.size in 21..22, "20 tiles and 1 each side, or 1 side at an edge: ${columns.size}")
        assertEquals(columns.size, columns.last() - columns.first() + 1)
        assertEquals(setOf(29, 31), tiles.map { it / 64 }.toSet())
    }

    @Test
    fun `a natural flood raises a disaster that covers what it floods`() {
        val s = state(rain = 8f) { flowRow(addBody(), 8) }
        val ctx = makeContext(1, s)
        repeat(3 * 365) { if (ctx.events.isEmpty()) s.pass(1, ctx) }
        val event = ctx.events.single()
        assertEquals(EventKind.DISASTER, event.kind)
        assertEquals("FLOOD", event.tag)
        assertEquals(-1, event.actor)
        assertTrue(event.keep)
        assertTrue(event.other >= 1, "the radius")
        for (t in s.flooded()) {
            val dx = StrictMath.abs(t % 16 - event.tile % 16)
            val dy = StrictMath.abs(t / 16 - event.tile / 16)
            assertTrue(maxOf(dx, dy) <= event.other, "tile $t is outside")
        }
    }

    @Test
    fun `a flood lasts 5 days, and takes 20 fatigue and 20 condition once`() {
        val s = state(rain = 0f)
        val t = s.tile(8, 8)
        s.paint(s.addMaterial(fuel = 6f), t)
        s.build(SiteType.HOUSE, t)
        s.world.fatigue[t] = 50
        ignite(s, t, byPerson = true)
        s.world.floodDays[t] = 5
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        assertEquals(0, s.world.fireDays[t].toInt(), "the water puts it out")
        assertEquals(20, s.world.fatigue[t].toInt(), "20 for the flood and 10 for the ash of the fire it put out")
        assertEquals(80, s.world.siteCondition[t].toInt())
        assertEquals(4, s.world.floodDays[t].toInt())
        s.pass(4, ctx)
        assertEquals(0, s.world.floodDays[t].toInt())
        assertEquals(80, s.world.siteCondition[t].toInt())
    }

    @Test
    fun `near the home of a warned settlement a flood does half the harm to sites`() {
        val s = state(rain = 0f)
        val town = s.addSettlement(s.tile(2, 2))
        town.aid[Aid.WARNING.ordinal] = 1f
        val near = s.tile(7, 7)
        val far = s.tile(8, 2)
        for (t in listOf(near, far)) {
            s.build(SiteType.HOUSE, t)
            s.world.floodDays[t] = 5
        }
        s.pass(1, makeContext(state = s))
        assertEquals(90, s.world.siteCondition[near].toInt())
        assertEquals(80, s.world.siteCondition[far].toInt())
    }

    /** How many of 4,000 people and 4,000 animals on flooded land drown in the 5 days of one flood. */
    private fun drowned(warned: Boolean): Pair<Int, Int> {
        val s = state(rain = 0f)
        if (warned) s.addSettlement(s.tile(0, 0)).aid[Aid.WARNING.ordinal] = 1f
        val t = s.tile(3, 3)
        repeat(4000) { s.makeHuman { slot -> tile[slot] = t } }
        val deer = s.addAnimalSpecies()
        repeat(4000) { s.addAnimal(deer, t) }
        s.world.floodDays[t] = 5
        s.pass(5, makeContext(state = s))
        val people = (0 until 4000).count { s.humans.health[it] == 0f }
        for (slot in 0 until 4000) {
            val harm = s.humans.harm[slot * DeathCause.entries.size + DeathCause.ACCIDENT.ordinal]
            assertEquals(s.humans.health[slot] == 0f, harm >= 100f)
        }
        return people to (0 until 4000).count { s.animals.health[it] == 0f }
    }

    @Test
    fun `those who stay in a flood drown with a chance of 1 in 200 a day, half of it where warned`() {
        val (people, animals) = drowned(warned = false)
        assertTrue(people in 70..130, "about 99, not $people")
        assertTrue(animals in 70..130, "about 99, not $animals")
        val (warned, _) = drowned(warned = true)
        assertTrue(warned in 30..72, "about 50, not $warned")
    }

    @Test
    fun `fish and birds do not drown`() {
        val s = state(rain = 0f)
        val t = s.tile(3, 3)
        val bird = s.addAnimalSpecies(flies = true)
        val fish = s.addAnimalSpecies(habitat = Habitat.WATER)
        repeat(2000) { s.addAnimal(if (it % 2 == 0) bird else fish, t) }
        repeat(20) {
            s.world.floodDays[t] = 5
            s.pass(5, makeContext(state = s))
        }
        assertTrue((0 until 2000).all { s.animals.health[it] == 100f })
    }

    @Test
    fun `drought comes on the first day of a year, more often when rain is scarce`() {
        fun droughts(rain: Float, day: Int): Int = (1L..400L).count { seed ->
            val s = state(rain)
            s.tick = day
            val ctx = makeContext(seed, s)
            s.pass(1, ctx)
            s.world.droughtDaysLeft > 0
        }
        val dry = droughts(rain = 0f, day = 365)
        assertTrue(dry in 70..125, "0.24 of 400, not $dry")
        val wet = droughts(rain = 5f, day = 730)
        assertTrue(wet in 5..35, "0.04 of 400, not $wet")
        assertEquals(0, droughts(rain = 0f, day = 366))
    }

    @Test
    fun `a drought lasts 120 days and is told to everyone`() {
        val s = state(rain = 0f)
        s.tick = 0
        var seed = 0L
        var ctx: FakeContext
        do {
            ctx = makeContext(++seed)
            s.tick = 0
            EnvironmentSystem().update(s, ctx)
        } while (s.world.droughtDaysLeft == 0)
        val event = ctx.events.single()
        assertEquals(EventKind.DISASTER, event.kind)
        assertEquals("DROUGHT", event.tag)
        assertEquals(-1, event.actor)
        assertEquals(-1, event.other, "the whole world")
        assertTrue(event.keep)
        var days = 1
        s.tick = 1
        while (s.world.droughtDaysLeft > 0) {
            s.pass(1, ctx)
            days++
        }
        assertEquals(120, days)
    }

    @Test
    fun `a player's storm lasts its days, with 3 strikes a day inside it`() {
        val s = state(rain = 0f)
        val centre = s.tile(8, 8)
        s.world.storms += Storm(centre, radius = 3, daysLeft = 3)
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        assertTrue(s.world.windy)
        assertEquals(3, ctx.raised(Phenomenon.STATIC_SPARK).size)
        s.pass(2, ctx)
        assertTrue(s.world.storms.isEmpty())
        s.pass(2, ctx)
        val strikes = ctx.raised(Phenomenon.STATIC_SPARK)
        assertEquals(9, strikes.size)
        for (t in strikes) assertTrue(t % 16 in 5..11 && t / 16 in 5..11, "strike at $t")
        assertTrue(ctx.raised(Phenomenon.MELTED_SAND).isEmpty(), "loam does not melt")
        assertTrue(ctx.events.isEmpty())
    }

    @Test
    fun `a player's storm wets the ground and wears the sites inside it`() {
        val s = state(rain = 0f)
        val inside = s.tile(8, 5)
        val outside = s.tile(12, 5)
        s.build(SiteType.HUT, inside)
        s.build(SiteType.HUT, outside)
        s.world.storms += Storm(s.tile(8, 8), radius = 3, daysLeft = 3)
        s.pass(1, makeContext(state = s))
        assertEquals(30, s.world.moisture[inside].toInt())
        assertEquals(0, s.world.moisture[outside].toInt())
        assertEquals(90, s.world.siteCondition[inside].toInt())
        assertEquals(100, s.world.siteCondition[outside].toInt())
    }

    @Test
    fun `lightning melts sand`() {
        val s = state(rain = 0f) { fill(addMaterial(hardness = 1f, fertility = 1f)) }
        s.world.storms += Storm(s.tile(8, 8), radius = 3, daysLeft = 1)
        val ctx = makeContext(state = s)
        s.pass(1, ctx)
        assertEquals(ctx.raised(Phenomenon.STATIC_SPARK), ctx.raised(Phenomenon.MELTED_SAND))
        assertEquals(3, ctx.raised(Phenomenon.MELTED_SAND).size)
    }

    @Test
    fun `lightning lights dry fuel as natural fire, and leaves damp ground`() {
        fun struck(moisture: Int): SimState {
            val s = state(rain = 0f) {
                fill(addMaterial(fuel = 6f))
                world.moisture.fill(moisture.toByte())
            }
            s.world.storms += Storm(s.tile(8, 8), radius = 3, daysLeft = 1)
            val ctx = makeContext(state = s)
            // Tick 12 recomputes rows 2 and 12 only, outside the storm
            s.tick = 12
            s.pass(1, ctx)
            return s
        }
        val dry = struck(moisture = 59)
        assertTrue(dry.world.fireDays.any { it > 0 })
        assertTrue(dry.world.litByPerson.all { it.toInt() == 0 })
        assertTrue(struck(moisture = 60).world.fireDays.all { it.toInt() == 0 })
    }

    @Test
    fun `natural storms strike once on some days, more often with more rain`() {
        fun strikes(rain: Float): Pair<Int, Int> {
            val s = state(rain)
            val ctx = makeContext(5, s)
            var windy = 0
            var most = 0
            var before = 0
            s.pass(2000, ctx) {
                if (s.world.windy) windy++
                val now = ctx.raised(Phenomenon.STATIC_SPARK).size
                most = maxOf(most, now - before)
                before = now
            }
            assertTrue(most <= 1)
            assertTrue(s.world.storms.isEmpty(), "a natural storm is not stored")
            return before to windy
        }
        val (none, calmDays) = strikes(rain = 0f)
        assertEquals(0, none)
        assertTrue(calmDays in 150..250, "windy 1 day in 10, not $calmDays of 2000")
        val (some, windyDays) = strikes(rain = 10f)
        assertTrue(some in 150..250, "1 day in 10, not $some of 2000")
        assertTrue(windyDays in 450..660, "0.2, and always in a storm: 0.28 of 2000, not $windyDays")
    }

    /** A river and a lake under the heaviest rain, each of them flooding many times a year. */
    private fun wetWorld() = state(rain = 10f) {
        flowRow(addBody(WaterKind.RIVER), 3)
        flowRow(addBody(WaterKind.LAKE), 12)
    }

    private fun simulation(s: SimState, rng: Map<Stream, LongArray>? = null, floods: (Int) -> Unit = {}): Simulation {
        val counter = object : SimSystem {
            override val name = "counter"

            override fun update(state: SimState, ctx: SimContext) = floods(ctx.events.count { it.tag == "FLOOD" })
        }
        return Simulation(s, listOf(EnvironmentSystem(), counter), emptyList(), FakeSigns(), FakeResources(), rng)
    }

    @Test
    fun `every flood is told, but the chronicle keeps only the first of each body in a year`() {
        val s = wetWorld()
        var told = 0
        val simulation = simulation(s) { told += it }
        repeat(50 * 365) { simulation.step() }
        val kept = s.chronicle.filter { it.tag == "FLOOD" }
        val bodyAndYear = kept.map { s.world.water[it.tile].toInt() to it.tick / 365 }
        assertEquals(bodyAndYear.distinct(), bodyAndYear)
        assertTrue(kept.size in 90..100, "${kept.size} entries of 2 bodies in 50 years")
        assertTrue(told > 4 * kept.size, "$told floods")
    }

    @Test
    fun `a save in the middle of a year does not let the same body in twice`() {
        val straight = wetWorld()
        simulation(straight).let { all -> repeat(3 * 365) { all.step() } }

        val half = wetWorld()
        val first = simulation(half)
        repeat(365 + 180) { first.step() }
        val file = ByteArrayOutputStream()
        SaveCodec.write(half, first.rngStates(), SaveMeta(0, "0"), file)
        val loaded = SaveCodec.read(file.toByteArray().inputStream(), fixtureTree) as LoadResult.Loaded
        val second = simulation(loaded.state, loaded.rng)
        repeat(3 * 365 - 365 - 180) { second.step() }

        fun told(s: SimState) = s.chronicle.map { listOf(it.tick, it.tag, it.tile) }
        assertEquals(told(straight), told(loaded.state))
    }

    @Test
    fun `a flood of the year before or of other water leaves the next one its entry`() {
        fun keeps(entry: SimState.() -> SimEvent): Boolean {
            val s = state(rain = 10f) {
                flowRow(addBody(WaterKind.RIVER), 8)
                tick = 400
                chronicle += entry()
            }
            val ctx = makeContext(1, s)
            repeat(300) { if (ctx.events.isEmpty()) s.pass(1, ctx) }
            return ctx.events.first().keep
        }
        fun flood(tick: Int, tile: Int) = SimEvent(tick, EventKind.DISASTER, other = 2, tile = tile, tag = "FLOOD", keep = true)
        assertTrue(keeps { flood(364, tile(3, 8)) }, "last year")
        assertTrue(keeps { flood(390, tile(3, 2)) }, "elsewhere")
        assertTrue(keeps { SimEvent(390, EventKind.DISASTER, tag = "DROUGHT", keep = true) }, "a drought, which has no place")
        assertFalse(keeps { flood(390, tile(3, 8)) })
    }
}
