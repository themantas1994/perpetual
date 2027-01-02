package game.perpetual.tools.soak

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.tools.printed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SoakTest {
    private fun simulation(state: SimState, change: (SimState, SimContext) -> Unit): Simulation {
        val system = object : SimSystem {
            override val name = "test"

            override fun update(state: SimState, ctx: SimContext) = change(state, ctx)
        }
        return Simulation(state, listOf(system), emptyList(), FakeSigns(), FakeResources(), strict = true)
    }

    private fun outcome(days: Int, state: SimState = makeState(), change: (SimState, SimContext) -> Unit) =
        soakWorld(state, simulation(state, change), days)

    @Test
    fun `a wrong option fails`() {
        val wrong = listOf(
            "--fast 1", "--years", "--years 0", "--years x", "--side 100", "--seeds 3..1", "--seeds a", "--founders 61", "--oxygen 11",
        )
        for (bad in wrong) {
            assertEquals(2, soak(bad.split(" ")), bad)
        }
    }

    @Test
    fun `it prints a line for each seed`() {
        var code = -1
        val out = printed { code = soak("--years 1 --seeds 4..5 --side 128".split(" ")) }
        assertEquals(0, code, out)
        assertTrue("species-kept" in out && out.lines().count { "animals lost:" in it } == 2, out)
        assertTrue("Lost all people: 0 of 2 worlds" in out, out)
        assertEquals(listOf("4", "5"), out.lines().map { it.trim().substringBefore(' ') }.filter { it.toIntOrNull() != null })
    }

    @Test
    fun `a world that keeps to the rules passes`() {
        assertNull(outcome(65) { _, _ -> }.fault)
    }

    @Test
    fun `an exception, a value out of range and a broken cap each fail, with the day`() {
        assertEquals("day 3: no", outcome(65) { s, _ -> check(s.tick < 3) { "no" } }.fault)
        assertTrue("moisture" in outcome(65) { s, _ -> s.world.moisture[4] = 101 }.fault!!)
        assertEquals("day 0: 10001 people and unborn children", outcome(65) { s, _ -> s.unborn = 10_001 }.fault)
        assertEquals("day 0: 20001 animals", outcome(65) { s, _ -> s.animals.count = 20_001 }.fault)
    }

    @Test
    fun `fire in air in which nothing burns fails`() {
        fun fault(oxygen: Float) = outcome(3) { s, _ ->
            s.world.air = s.world.air.copy(oxygen = oxygen)
            s.firstKnown[s.tree.node("make-fire").index] = 1
        }.fault
        assertEquals("day 0: somebody makes fire where nothing burns", fault(4.9f))
        assertNull(fault(5f))
    }

    @Test
    fun `it counts the people on the way`() {
        val state = makeState { tree.nodes.forEach { firstKnown[it.index] = 5 } }
        val result = outcome(51 * 365, state) { s, _ -> if (s.tick == 26 * 365) s.makeHuman() }
        assertEquals(listOf(0, 1), result.peopleThen)
        assertEquals(listOf(1, 1, 6), listOf(result.mostPeople, result.people, result.nodesFound))
    }

    @Test
    fun `it names the species that are gone`() {
        val state = makeState {
            for (name in listOf("Deer", "Wolf")) {
                animalSpecies += AnimalSpecies(
                    animalSpecies.size, name, 0, IntArray(0), IntArray(0), 5f, 5f, 1, 1, 1, 1, 1, Habitat.LAND, false, 1f, FloatArray(5),
                )
            }
            plantSpecies += PlantSpecies(0, "Grass", 0, 1f, 0f, 0f, 0f, 0f, Habitat.LAND, FloatArray(5), alive = true)
            plantSpecies += PlantSpecies(1, "Reed", 0, 1f, 0f, 0f, 0f, 0f, Habitat.LAND, FloatArray(5))
            animals.species[animals.add(7)] = 1
        }
        val result = outcome(1, state) { _, _ -> }
        assertEquals(listOf("Deer") to listOf("Reed"), result.animalsLost to result.plantsLost)
    }

    @Test
    fun `it tells when things were first known and who died of what`() {
        val state = makeState()
        state.firstKnown[state.tree.node("make-fire").index] = 800
        val row = outcome(40, state) { s, ctx ->
            if (s.tick < 2) ctx.events += SimEvent(s.tick, EventKind.DEATH, tag = DeathCause.COLD.name)
        }
        assertEquals(mapOf("make-fire" to 3), row.firstYears)
        assertEquals(mapOf(DeathCause.COLD to 2), row.deaths)
    }
}
