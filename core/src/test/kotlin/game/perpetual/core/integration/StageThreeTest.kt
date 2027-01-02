package game.perpetual.core.integration

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.growLife
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.nature.NatureSystem
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Stage 3 as the app runs it: a world with founders after its five years of nature, then [newSimulation], which stops at any wrong value. */
class StageThreeTest {
    private val tree: TechTree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    private fun land(founders: Int = 30, blank: Boolean = false): SimState {
        val air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)
        return generateWorld(WorldSpec(20_260_101, 128, 0.45f, 2f, 1f, air, founders, perpetualFounders = 0, blank = blank), tree)
    }

    private fun Simulation.ok(command: Command): Int = (apply(command) as CommandResult.Ok).newId

    private fun SimState.saved(simulation: Simulation): LoadResult.Loaded {
        val file = ByteArrayOutputStream()
        SaveCodec.write(this, simulation.rngStates(), SaveMeta(0, "0.1.0"), file)
        return SaveCodec.read(file.toByteArray().inputStream(), tree) as LoadResult.Loaded
    }

    /** Runs to [until], with what the player does to people on the way. */
    private fun play(s: SimState, simulation: Simulation, until: Int) {
        while (s.tick < until) {
            val h = s.humans
            when (s.tick) {
                GROWN + 20 -> {
                    val guest = simulation.ok(Command.PlaceHuman(h.tile[0], Sex.F, 20f, perpetual = false))
                    simulation.ok(Command.EditHuman(guest, HumanPatch(name = "Guest", traits = mapOf(Trait.CURIOSITY to 1f))))
                    for (node in listOf("make-fire", "fishing", "shelter-building")) {
                        for (slot in 0 until 5) simulation.apply(Command.GrantNode(h.id[slot], tree.node(node).index))
                    }
                }

                GROWN + 120 -> simulation.ok(Command.Kill(h.id[7]))

                GROWN + 150 -> simulation.ok(Command.Disaster(DisasterKind.DISEASE, h.tile[0], 5))

                GROWN + 250 -> simulation.ok(Command.Heal(h.id[0]))
            }
            simulation.step()
        }
    }

    @Test
    fun `the founders come after the five years, and live together`() {
        val s = land()
        growLife(s, strict = true)
        assertEquals(listOf(GROWN, 30, 0), listOf(s.tick, s.humans.count, s.unborn))
        assertEquals(1, (0 until 30).map { s.humans.tile[it] }.distinct().size)

        val simulation = newSimulation(s, strict = true)
        repeat(365) { simulation.step() }
        assertTrue(s.humans.count >= 15, "${s.humans.count} people after a year")
        assertEquals(1, s.chronicle.count { it.kind == EventKind.SETTLEMENT_FOUNDED })
        assertTrue(s.firstKnown.any { it >= GROWN }, "they have found something out")
        assertTrue(s.chronicle.any { it.kind == EventKind.DISCOVERY && it.actorName != null })
        // Nobody is alone: each has memories and bonds of their own
        val minds = (0 until s.humans.count).map { s.minds.getValue(s.humans.id[it]) }
        assertTrue(minds.all { it.memories.isNotEmpty() && it.bonds.isNotEmpty() })
    }

    @Test
    fun `nobody starts on a blank world`() {
        val s = land(blank = true).also { growLife(it, strict = true) }
        assertEquals(0 to 0, s.tick to s.humans.count)
    }

    @Test
    fun `T-ENG-1 the same seed and commands give the same people`() {
        val hashes = List(2) {
            val s = land().also { growLife(it, strict = true) }
            play(s, newSimulation(s, strict = true), GROWN + 400)
            stateHash(s)
        }
        assertEquals(hashes[0], hashes[1])
    }

    @Test
    fun `T-ENG-2 saving and loading in the middle changes nothing`() {
        val straight = land().also { growLife(it, strict = true) }
        val without = newSimulation(straight, strict = true)
        val half = straight.saved(without).state
        play(straight, without, GROWN + 400)

        val first = newSimulation(half, strict = true)
        play(half, first, GROWN + 161)
        val loaded = half.saved(first)
        val second = newSimulation(loaded.state, loaded.rng, strict = true)
        play(loaded.state, second, GROWN + 400)

        assertEquals(stateHash(straight), stateHash(loaded.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
    }

    @Test
    fun `a world saved in stage 2 goes on, and people can be placed in it`() {
        val old = land(founders = 0).also { growLife(it, strict = true) }
        // As stage 2 ran it
        val nature = Simulation(old, listOf(EnvironmentSystem(), NatureSystem()), emptyList(), StageTwoSigns, DistanceResourceIndex())
        repeat(100) { nature.step() }
        old.signs.fill(0)
        val loaded = old.saved(nature)
        val s = loaded.state
        val simulation = newSimulation(s, loaded.rng, strict = true)
        val shore = s.world.water.indices.first { t ->
            s.world.water[t] == 0.toByte() && simulation.context.resources.distance(ResourceTag.FRESH_WATER, t) in 2..3
        }
        repeat(10) { simulation.ok(Command.PlaceHuman(shore, if (it % 2 == 0) Sex.F else Sex.M, 25f, perpetual = false)) }
        repeat(200) { simulation.step() }
        assertTrue(s.humans.count >= 5, "${s.humans.count} people")
        assertEquals(1, s.settlements.size)
    }

    @Test
    fun `World laws can foul the water that people walk to, and a save made then goes on`() {
        val s = land().also { growLife(it, strict = true) }
        val simulation = newSimulation(s, strict = true)
        repeat(30) { simulation.step() }
        val away = s.world.water.indices.filter { t ->
            s.world.water[t] == 0.toByte() && simulation.context.resources.distance(ResourceTag.FRESH_WATER, t) in 7..9
        }
        for (body in s.world.bodies.filter { it.salt <= 3f }) {
            val foul = WaterBody(body.id, body.name, body.kind, body.salt, 4f, body.acid, body.nourishment, body.emptyDays)
            simulation.ok(Command.EditWater(foul))
        }
        repeat(5) {
            val id = simulation.ok(Command.PlaceHuman(away[it * away.size / 5], Sex.F, 25f, perpetual = false))
            simulation.ok(Command.EditHuman(id, HumanPatch(needs = mapOf(Need.THIRST to 95f))))
        }
        val file = ByteArrayOutputStream()
        SaveCodec.write(s, simulation.rngStates(), SaveMeta(0, "0.1.0"), file)
        repeat(10) { simulation.step() }

        val loaded = SaveCodec.read(file.toByteArray().inputStream(), tree) as LoadResult.Loaded
        val again = newSimulation(loaded.state, loaded.rng, strict = true)
        repeat(10) { again.step() }
        assertEquals(stateHash(s), stateHash(loaded.state))
    }

    private object StageTwoSigns : Signs {
        override fun raise(tile: Int, phenomenon: Int) = Unit

        override fun near(tile: Int): Long = 0

        override fun roll(tick: Int) = Unit
    }

    private companion object {
        const val GROWN = 5 * 365
    }
}
