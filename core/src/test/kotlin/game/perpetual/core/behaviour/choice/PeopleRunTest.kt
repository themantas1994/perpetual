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
