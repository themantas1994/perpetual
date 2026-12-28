package game.perpetual.core.integration

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Stage 1 as the app runs it: a generated world, the shipped tech tree and [newSimulation], which here stops at any wrong value. */
class StageOneTest {
    private val tree: TechTree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    private fun world(seed: Long = 20_260_101, blank: Boolean = false, rain: Float = 8f): SimState {
        val air = Air(oxygen = 9f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = rain)
        return generateWorld(WorldSpec(seed, 128, 0.45f, 2f, 1f, air, founders = 0, perpetualFounders = 0, blank = blank), tree)
    }

    private fun Simulation.ok(command: Command): Int = (apply(command) as CommandResult.Ok).newId

    /** Runs to [until], and does what the player does on the way: every command that stage 1 has. */
    private fun play(state: SimState, simulation: Simulation, until: Int) {
        val block = IntArray(400) { (40 + it / 20) * 128 + 50 + it % 20 }
        while (state.tick < until) {
            when (state.tick) {
                100 -> simulation.ok(Command.Paint(block, material = 4))

                250 -> {
                    val lake = simulation.ok(Command.CreateWater(WaterBody(-1, "New lake", WaterKind.LAKE, 0f, 2f, 1f, 6f)))
                    simulation.ok(Command.PaintWater(block.copyOf(200), lake))
                }

                300 -> simulation.ok(Command.UndoPaint)

                700 -> simulation.ok(Command.SetAir(AirPatch(oxygen = 10f, rain = 9f)))

                900 -> {
                    val old = state.world.bodies.first()
                    simulation.ok(Command.EditWater(WaterBody(old.id, "Salt", old.kind, 9f, 1f, 5f, 2f)))
                }

                1_200 -> simulation.ok(Command.DefineMaterial(state.world.materials[4].let { it.apply { fuel = 9f } }))
            }
            simulation.step()
        }
    }

    @Test
    fun `T-ENG-1 the same seed and commands give the same world after 2,000 ticks`() {
        val hashes = List(2) { world().let { s -> play(s, newSimulation(s, strict = true), 2_000).let { stateHash(s) } } }
        assertEquals(hashes[0], hashes[1])

        val other = world(seed = 5).also { play(it, newSimulation(it, strict = true), 2_000) }
        assertNotEquals(hashes[0], stateHash(other))
    }

    @Test
    fun `T-ENG-2 saving and loading in the middle changes nothing`() {
        val straight = world()
        val without = newSimulation(straight, strict = true)
        play(straight, without, 1_000)

        val half = world()
        val first = newSimulation(half, strict = true)
        play(half, first, 500)
        val file = ByteArrayOutputStream()
        SaveCodec.write(half, first.rngStates(), SaveMeta(0, "0.1.0"), file)
        val loaded = SaveCodec.read(file.toByteArray().inputStream(), tree) as LoadResult.Loaded
        val second = newSimulation(loaded.state, loaded.rng, strict = true)
        play(loaded.state, second, 1_000)

        assertEquals(stateHash(straight), stateHash(loaded.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
    }

    @Test
    fun `weather and fire go on, and the world shows what the player changed`() {
        val s = world(rain = 6f)
        val simulation = newSimulation(s, strict = true)
        val moisture = s.world.moisture.copyOf()
        var fires = 0
        repeat(3 * 365) {
            simulation.step()
            fires += s.world.fireDays.count { it > 0 }
        }
        assertTrue(!moisture.contentEquals(s.world.moisture))
        assertTrue(fires > 0, "no fire in three years with 90% oxygen")

        val land = s.world.water.indices.first { s.world.water[it] == 0.toByte() }
        simulation.ok(Command.Paint(intArrayOf(land), material = 11))
        assertEquals(0, simulation.context.resources.distance(ResourceTag.COPPER, land))
    }

    @Test
    fun `a blank world has no water until it is painted`() {
        val s = world(blank = true)
        val simulation = newSimulation(s, strict = true)
        assertEquals(255, simulation.context.resources.distance(ResourceTag.WATER, 0))
        assertEquals(CommandResult.Refused(Refusal.UNKNOWN_BODY), simulation.apply(Command.PaintWater(intArrayOf(5), 1)))

        val river = simulation.ok(Command.CreateWater(WaterBody(-1, "River", WaterKind.RIVER, 0f, 0f, 1f, 5f)))
        simulation.ok(Command.PaintWater(intArrayOf(5), river))
        repeat(60) { simulation.step() }
        assertEquals(5, simulation.context.resources.distance(ResourceTag.FRESH_WATER, 0))
    }
}
