package game.perpetual.core.nature

import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.PaintHandler
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Seeding a generated world, and the first years of weather and nature in it. */
class LivingWorldTest {
    private fun world(seed: Long = 7, blank: Boolean = false): SimState {
        val spec = WorldSpec(seed, 128, 0.45f, 2f, 1f, defaultAir, founders = 0, perpetualFounders = 0, blank = blank)
        return generateWorld(spec, fixtureTree)
    }

    private fun seeded(seed: Long = 7) = world(seed).also { seedLife(it, createRng(seed, Stream.NATURE)) }

    private fun simulation(s: SimState, rng: Map<Stream, LongArray>? = null) = Simulation(
        s,
        listOf(EnvironmentSystem(), natureSystem()),
        listOf(PaintHandler(), NatureHandler()),
        FakeSigns(),
        DistanceResourceIndex(),
        rng,
        strict = true,
    )

    @Test
    fun `each plant stands on a quarter of the tiles that suit it`() {
        val s = seeded()
        var land = 0
        for (t in 0 until s.world.tiles) if (s.world.water[t] == 0.toByte()) land++
        for (p in s.plantSpecies) {
            val biomass = (0 until s.world.tiles).map { s.plants[it * 24 + p.id].toInt() }.filter { it > 0 }
            assertTrue(biomass.all { it in 10..60 }, p.name)
            assertTrue(biomass.size <= if (p.habitat == Habitat.WATER) s.world.tiles - land else land)
        }
        val grass = (0 until s.world.tiles).count { s.plants[it * 24] > 0 }
        val fertile = (0 until s.world.tiles).count {
            s.world.water[it] == 0.toByte() && s.world.materials[s.world.material[it].toInt()].let { m -> m.fertility > 0 && m.poison <= 3 }
        }
        assertEquals(0.25, grass / fertile.toDouble(), 0.02)
        assertEquals(0, s.tick)
    }

    @Test
    fun `the animals of the table are placed, grown and in places where they can live`() {
        val s = seeded()
        val start = listOf(500, 350, 300, 200, 250, 700, 500, 300, 50, 30, 40, 900, 150, 300)
        // The table is for a side of 192; a world of 128 has four ninths of its tiles
        assertEquals(start.map { Math.round(it * 4 / 9f) }, List(14) { s.alive(it) })
        val a = s.animals
        for (slot in 0 until a.count) {
            val kind = s.animalSpecies[a.species[slot].toInt()]
            assertEquals(kind.habitat == Habitat.WATER, s.world.water[a.tile[slot]] != 0.toByte())
            assertTrue(-a.bornTick[slot] >= kind.matureDays)
        }
    }

    @Test
    fun `animals begin where no season harms them, or where the worst one harms them least`() {
        /** For each animal of the species its stress in the worse of the two extreme seasons. */
        fun harm(s: SimState, species: Int): List<Float> {
            val a = s.animals
            val of = (0 until a.count).filter { a.species[it].toInt() == species }
            val seasons = listOf(171, 354).map { day ->
                s.tick = day
                of.map { stress(a.tolerance, it * 5, effectiveWarmth(s, a.tile[it]), s.world.air.oxygen, 0f) }
            }
            return of.indices.map { maxOf(seasons[0][it], seasons[1][it]) }
        }
        val s = seeded()
        for (kind in s.animalSpecies) assertEquals(0f, harm(s, kind.id).max(), 0.11f, kind.name)

        // At a warmth of 9 the edges have 9.5 in their summer, 1 more than a bear bears, and everywhere else is worse
        val hot = world().also { it.world.air = it.world.air.copy(warmth = 9f) }
        seedLife(hot, createRng(7, Stream.NATURE))
        val bears = harm(hot, BEAR)
        assertTrue(bears.min() in 1f..1.3f, "${bears.min()}")
        assertTrue(bears.max() <= bears.min() + 0.11f, "${bears.max()}")
    }

    @Test
    fun `hunters begin in fours of both sexes, beside prey`() {
        val s = seeded()
        val a = s.animals
        val wolves = (0 until a.count).filter { a.species[it].toInt() == WOLF }
        for (four in wolves.chunked(4)) {
            assertTrue(four.maxOf { x -> four.maxOf { distance(128, a.tile[x], a.tile[it]) } } <= 6)
            assertEquals((four.size + 1) / 2, four.count { a.female[it] })
        }
        val prey = (0 until a.count).filter { a.species[it].toInt() in s.animalSpecies[WOLF].eatsAnimals }
        assertTrue(wolves.all { w -> prey.any { distance(128, a.tile[w], a.tile[it]) <= 3 } })
    }

    @Test
    fun `a blank world gets the species and no life`() {
        val s = world(blank = true).also { seedLife(it, createRng(1, Stream.NATURE)) }
        assertEquals(13 to 14, s.plantSpecies.size to s.animalSpecies.size)
        assertEquals(0, s.animals.count)
        assertTrue(s.plants.all { it == 0.toByte() })
    }

    @Test
    fun `T-ENG-1 the same seed gives the same life`() {
        fun run(seed: Long) = seeded(seed).also { s -> simulation(s).let { sim -> repeat(400) { sim.step() } } }.let(::stateHash)
        assertEquals(run(7), run(7))
        assertNotEquals(run(7), run(8))
    }

    @Test
    fun `T-ENG-2 saving and loading in the middle changes nothing`() {
        val straight = seeded()
        val without = simulation(straight)
        repeat(600) { without.step() }

        val half = seeded()
        val first = simulation(half)
        repeat(301) { first.step() }
        val file = ByteArrayOutputStream()
        SaveCodec.write(half, first.rngStates(), SaveMeta(0, "0.1.0"), file)
        val loaded = SaveCodec.read(file.toByteArray().inputStream(), fixtureTree) as LoadResult.Loaded
        val second = simulation(loaded.state, loaded.rng)
        repeat(299) { second.step() }

        assertEquals(stateHash(straight), stateHash(loaded.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
    }

    @Test
    fun `after the five years of nature that begin a world most species live`() {
        for (seed in 1L..3L) {
            val s = seeded(seed)
            val simulation = simulation(s)
            repeat(5 * 365) { simulation.step() }
            val animals = s.animalSpecies.count { s.alive(it.id) > 0 }
            val plants = s.plantSpecies.count { it.alive }
            println("Seed $seed after 5 years: ${s.animalSpecies.associate { it.name to s.alive(it.id) }}, $plants plant species")
            assertTrue(animals >= 10, "$animals animal species left")
            assertTrue(plants >= 10, "$plants plant species left")
            assertTrue(s.animals.count in 1000..15_000)
            for (id in listOf(LARGE_FISH, BEAR)) assertTrue(s.alive(id) > 0, "seed $seed: ${s.animalSpecies[id].name}")
            assertTrue(s.plantSpecies[SAP_TREE].alive, "seed $seed: sap tree")
        }
    }
}
