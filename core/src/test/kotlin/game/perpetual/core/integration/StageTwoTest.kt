package game.perpetual.core.integration

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.growLife
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Stage 2 as the app runs it: a generated world with its five years of nature, then [newSimulation], which here stops at any wrong value. */
class StageTwoTest {
    private val tree: TechTree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    private fun land(seed: Long = 20_260_101, blank: Boolean = false): SimState {
        val air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)
        return generateWorld(WorldSpec(seed, 128, 0.45f, 2f, 1f, air, founders = 0, perpetualFounders = 0, blank = blank), tree)
    }

    private fun Simulation.ok(command: Command): Int = (apply(command) as CommandResult.Ok).newId

    private fun SimState.saved(simulation: Simulation): LoadResult.Loaded {
        val file = ByteArrayOutputStream()
        SaveCodec.write(this, simulation.rngStates(), SaveMeta(0, "0.1.0"), file)
        return SaveCodec.read(file.toByteArray().inputStream(), tree) as LoadResult.Loaded
    }

    private fun SimState.livingSpecies() = (0 until animals.count).map { animals.species[it] }.distinct().size

    private fun fern() = PlantSpecies(-1, "Fern", 0x203040, 0.2f, 0f, 1f, 2f, 0f, Habitat.LAND, floatArrayOf(2f, 9f, 3f, 3f, 3f))

    private fun elk(grass: Int) = AnimalSpecies(
        -1, "Elk", 0x405060, intArrayOf(grass), intArrayOf(), 6f, 5f, 5, 1, 200, 500, 5_000, Habitat.LAND, false, 0.03f,
        floatArrayOf(2f, 9f, 3f, 3f, 3f),
    )

    /** Runs to [until], and gives every command of stage 2 on the way. */
    private fun play(s: SimState, simulation: Simulation, until: Int) {
        val meadow = s.world.water.indices.filter { s.world.water[it] == 0.toByte() }.take(300).toIntArray()
        while (s.tick < until) {
            when (s.tick) {
                GROWN + 20 -> {
                    val fern = simulation.ok(Command.DefinePlant(fern()))
                    simulation.ok(Command.SetPlants(meadow, fern, 60))
                    val elk = simulation.ok(Command.DefineAnimal(elk(fern)))
                    simulation.ok(Command.SpawnAnimals(elk, meadow[150], 40))
                }

                GROWN + 70 -> simulation.ok(Command.SetPlants(meadow.copyOf(100), -1, 0))

                GROWN + 90 -> simulation.ok(Command.UndoPaint)

                GROWN + 120 -> {
                    simulation.ok(Command.EditAnimal(s.animals.id[0], AnimalPatch(health = 50f)))
                    simulation.ok(Command.RemoveAnimal(s.animals.id[1]))
                }
            }
            simulation.step()
        }
    }

    @Test
    fun `a new world lives for five years before the player comes`() {
        val s = land()
        val told = ArrayList<Float>()
        growLife(s, strict = true) { told += it }
        assertEquals(GROWN, s.tick)
        assertEquals(GROWN, told.size)
        assertEquals(told.sorted(), told)
        assertEquals(1f, told.last())
        assertTrue(s.livingSpecies() >= 10, "${s.livingSpecies()} animal species")
        assertTrue(s.plantSpecies.count { it.alive } >= 10)
        assertEquals(5, s.years.size, "the years of nature are counted")
    }

    @Test
    fun `a blank world gets its species at once and waits for the player`() {
        val s = land(blank = true)
        growLife(s, strict = true)
        assertEquals(listOf(0, 13, 14, 0), listOf(s.tick, s.plantSpecies.size, s.animalSpecies.size, s.animals.count))
    }

    @Test
    fun `whoever is told of the progress can end the work`() {
        val s = land()
        assertThrows(IllegalStateException::class.java) { growLife(s) { check(it < 0.01f) } }
        assertTrue(s.tick < 30)
    }

    @Test
    fun `T-ENG-1 the same seed and commands give the same living world`() {
        val hashes = List(2) {
            val s = land().also { growLife(it, strict = true) }
            play(s, newSimulation(s, strict = true), GROWN + 300)
            stateHash(s)
        }
        assertEquals(hashes[0], hashes[1])
    }

    @Test
    fun `T-ENG-2 saving and loading in the middle changes nothing`() {
        val straight = land().also { growLife(it, strict = true) }
        val without = newSimulation(straight, strict = true)
        val half = straight.saved(without).state
        play(straight, without, GROWN + 300)

        val first = newSimulation(half, strict = true)
        play(half, first, GROWN + 101)
        // The undo list is lost with a load, so nothing is taken back after it
        val loaded = half.saved(first)
        val second = newSimulation(loaded.state, loaded.rng, strict = true)
        play(loaded.state, second, GROWN + 300)

        assertEquals(stateHash(straight), stateHash(loaded.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
    }

    @Test
    fun `the days after the five years do not draw the numbers of the first days again`() {
        val s = land(blank = true)
        val start = newSimulation(s).rngStates()
        s.tick = GROWN
        val later = newSimulation(s).rngStates()
        for (stream in Stream.entries) assertFalse(start.getValue(stream).contentEquals(later.getValue(stream)), "$stream")
        for (stream in Stream.entries) assertArrayEquals(later[stream], newSimulation(s).rngStates()[stream])
    }

    @Test
    fun `a world saved in stage 1 gets the species and no life, and takes the commands of stage 2`() {
        val old = land()
        val loaded = old.saved(Simulation(old, emptyList(), emptyList(), FakeSigns(), FakeResources()))
        assertEquals(0, loaded.state.plantSpecies.size + loaded.state.animalSpecies.size)
        val s = loaded.state
        val simulation = newSimulation(s, loaded.rng, strict = true)
        assertEquals(listOf(13, 14, 0), listOf(s.plantSpecies.size, s.animalSpecies.size, s.animals.count))

        val ground = s.world.water.indices.filter { s.world.water[it] == 0.toByte() }
        simulation.ok(Command.SetPlants(ground.toIntArray(), 0, 50))
        simulation.ok(Command.SpawnAnimals(5, ground[ground.size / 2], 100))
        assertEquals(CommandResult.Refused(Refusal.WRONG_HABITAT), simulation.apply(Command.SpawnAnimals(11, ground[0], 1)))
        repeat(60) { simulation.step() }
        assertTrue(s.animals.count > 0)
        // And once it has them, they are its own
        s.plantSpecies[0].name = "Green"
        newSimulation(s, simulation.rngStates())
        assertEquals("Green" to 13, s.plantSpecies[0].name to s.plantSpecies.size)
    }

    private companion object {
        const val GROWN = 5 * 365
    }
}
