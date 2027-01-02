package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.humans.DiseaseSystem
import game.perpetual.core.humans.LifecycleSystem
import game.perpetual.core.humans.MemorySystem
import game.perpetual.core.humans.placeFounders
import game.perpetual.core.nature.NatureSystem
import game.perpetual.core.nature.seedLife
import game.perpetual.core.perpetual.PerpetualSystem
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The first years of the founders in a world as the game makes it, with the systems that are built. Nobody knows or learns anything. */
class FoundersTest {
    /** The people who are left at the end of each of [years] after five years of nature alone. */
    private fun peopleByYear(seed: Long, years: Int): List<Int> {
        val spec = WorldSpec(seed, 192, 0.45f, 2f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), founders = 30, perpetualFounders = 2)
        val s = generateWorld(spec, shippedTree)
        seedLife(s, createRng(seed, Stream.NATURE))
        val systems = listOf(
            EnvironmentSystem(),
            NatureSystem(),
            BehaviourSystem(emptyMap()),
            SettlementSystem(),
            ViolenceSystem(),
            DiseaseSystem(),
            LifecycleSystem(),
            PerpetualSystem(),
            MemorySystem(),
        )
        val simulation = Simulation(s, systems, emptyList(), FakeSigns(), DistanceResourceIndex(), strict = true)
        repeat(5 * YEAR) { simulation.step() }
        placeFounders(s, simulation.context)
        return List(years) {
            repeat(YEAR) { simulation.step() }
            s.humans.count
        }
    }

    @Test
    fun `30 founders who know nothing do not starve in their first 3 years`() {
        for (seed in 5L..6L) {
            val people = peopleByYear(seed, 3)
            println("world $seed: $people people at the end of each year")
            assertTrue(people.last() >= 15, "world $seed: $people people at the end of each year")
        }
    }
}
