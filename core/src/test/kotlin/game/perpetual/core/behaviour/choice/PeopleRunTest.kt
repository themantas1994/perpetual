package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.Executors

/** People, settlements, weather and a stand-in for nature and birth together, for years on end. */
class PeopleRunTest {
    /** A generated world with edible plants and [people] in one place near water, who know nothing. */
    private fun world(seed: Long, people: Int = 30): SimState {
        val spec = WorldSpec(seed, 128, 0.45f, 2f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), founders = 0, perpetualFounders = 0)
        val s = generateWorld(spec, shippedTree)
        val rng = createRng(seed, Stream.NATURE)
        // Wood, edible value and growth of grass, grain, pulses, berries and broadleaf trees (spec 3.3)
        val plants =
            listOf(Triple(0f, 1f, 0.25f), Triple(0f, 8f, 0.22f), Triple(0f, 7f, 0.2f), Triple(3f, 6f, 0.12f), Triple(9f, 3f, 0.04f))
        for ((woody, edible, growth) in plants) {
            s.plantSpecies += PlantSpecies(s.plantSpecies.size, "", 0, growth, woody, 2f, edible, 0f, Habitat.LAND, FloatArray(5))
        }
        for (t in 0 until s.world.tiles) {
            if (s.world.water[t].toInt() != 0) continue
            for (p in s.plantSpecies) if (rng.chance(0.25f)) s.plants[t * 24 + p.id] = (10 + rng.int(50)).toByte()
        }
        val resources = DistanceResourceIndex().also { it.rebuild(s) }
        val search = SiteSearch(Walker(FakeOthers()))
        val start = (0 until s.world.tiles)
            .filter { s.world.water[it].toInt() == 0 && resources.distance(ResourceTag.FRESH_WATER, it) <= 3 }
            .maxBy { search.edibleNear(s, it) }
        repeat(people) { i ->
            s.person(start) {
                sex[it] = (i % 2).toByte()
                age(it, 16f + i % 30)
                for (t in 0 until 8) traits[it * 8 + t] = rng.normal(0.5f, 0.15f).coerceIn(0f, 1f)
            }
        }
        return s
    }

    private fun run(s: SimState, days: Int, systems: () -> List<SimSystem>, each: () -> Unit = {}): Simulation {
        val life = LittleLife(births = true)
        val parts = FakeOthers()
        val behaviour = systems()
        // With new systems every day nothing can be carried over from the day before
        val fresh = object : SimSystem {
            override val name = "people"

            override fun update(state: SimState, ctx: SimContext) = (if (behaviour.isEmpty()) people(parts) else behaviour).forEach {
                it.update(state, ctx)
            }
        }
        val all = listOf(EnvironmentSystem { _, _ -> 5 }, fresh, life)
        val simulation = Simulation(s, all, emptyList(), FakeSigns(), DistanceResourceIndex(), strict = true)
        repeat(days) {
            simulation.step()
            each()
        }
        return simulation
    }

    private fun people(parts: FakeOthers = FakeOthers()): List<SimSystem> =
        listOf(BehaviourSystem(emptyMap(), parts), SettlementSystem(parts))

    @Test
    fun `the same seed gives the same people, another seed others`() {
        val hashes = listOf(1L, 1L, 2L).map { seed -> world(seed).also { run(it, 400, ::people) }.let(::stateHash) }
        assertEquals(hashes[0], hashes[1])
        assertNotEquals(hashes[0], hashes[2])
    }

    @Test
    fun `nothing is carried from one day to the next but the state`() {
        val kept = world(3).also { run(it, 400, ::people) }
        val fresh = world(3).also { run(it, 400, { emptyList() }) }
        assertEquals(stateHash(kept), stateHash(fresh))
    }

    /**
     * What happens to the land of [s] as the days pass: a bridge near where people start is there from day 100 to day 200, and the
     * 30 tiles of land at and round the home are under water from day 150 to 160. It counts the people whom that water catches.
     */
    private class Changes(private val s: SimState) : () -> Unit {
        private val bridged = nearest(s.humans.tile[0]).filter { s.world.water[it].toInt() != 0 }.take(12)
        private var flooded = emptyList<Int>()
        var swimmers = 0

        private fun nearest(from: Int) = (0 until s.world.tiles).sortedBy { apart(s, from, it) }

        override fun invoke() {
            val bridge = SiteType.BRIDGE.ordinal.toByte()
            when (s.tick) {
                100 -> bridged.forEach {
                    s.world.siteType[it] = bridge
                    s.world.siteCondition[it] = 100
                }

                150 -> {
                    flooded = nearest(s.settlements.first().home).filter { s.world.water[it].toInt() == 0 }.take(30)
                    flooded.forEach { s.world.water[it] = s.world.water[bridged[0]] }
                    swimmers = (0 until s.humans.count).count { s.humans.tile[it] in flooded }
                }

                160 -> flooded.forEach { s.world.water[it] = 0 }

                200 -> bridged.forEach {
                    s.world.siteType[it] = 0
                    s.world.siteCondition[it] = 0
                }
            }
        }
    }

    @Test
    fun `nor when a bridge comes and goes and the land near home is under water for a while`() {
        val kept = world(3)
        val land = Changes(kept)
        run(kept, 400, ::people, land)

        val fresh = world(3)
        val same = Changes(fresh)
        val simulation = run(fresh, 0, { emptyList() })
        // What a day is read into is kept by thread, so a new thread makes that anew as well
        repeat(8) {
            val thread = Executors.newSingleThreadExecutor()
            thread.submit {
                repeat(50) {
                    simulation.step()
                    same()
                }
            }.get()
            thread.shutdown()
        }
        assertEquals(400, fresh.tick)
        assertTrue(land.swimmers > 0, "the water came where nobody was")
        assertEquals(stateHash(kept), stateHash(fresh))
    }

    @Test
    fun `30 people who know nothing live for 10 years in each of 3 worlds, near their homes`() {
        for (seed in 1L..3L) {
            val s = world(seed)
            var days = 0L
            var away = 0L
            run(s, 10 * YEAR, ::people) {
                for (slot in 0 until s.humans.count) {
                    days++
                    val town = s.settlement(s.humans.settlement[slot])
                    if (town == null || apart(s, town.home, s.humans.tile[slot]) > 8) away++
                }
                for (slot in 0 until s.humans.count) {
                    assertTrue(
                        !isInWater(s, s.humans.tile[slot]),
                        "someone without a boat is in the water",
                    )
                }
            }
            assertTrue(s.humans.count >= 25, "world $seed has ${s.humans.count} people left")
            assertTrue(away < days / 8, "world $seed: $away of $days days far from home")
            assertTrue(s.chronicle.any { it.kind == EventKind.SETTLEMENT_FOUNDED })
        }
    }

    @Test
    fun `a state in which every field is filled with chance values stops nobody`() {
        val s = makeFullState()
        val parts = FakeOthers()
        val ctx = s.mapContext()
        val systems = listOf(BehaviourSystem(Mode.entries.associateWith { FakeRule() }, parts), SettlementSystem(parts))
        repeat(60) {
            systems.forEach { it.update(s, ctx) }
            s.tick++
        }
        assertTrue((0 until s.humans.count).all { s.humans.tile[it] in 0 until s.world.tiles })
    }
}
