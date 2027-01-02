package game.perpetual.core.integration

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.gameSystems
import game.perpetual.core.engine.growLife
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.humans.LifecycleSystem
import game.perpetual.core.humans.MemorySystem
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.perpetual.PerpetualSystem
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flow
import game.perpetual.core.world.tile
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/** Stage 4 as the app runs it (spec 12.6): Perpetuals in a grown world, under [newSimulation], which stops at any wrong value. */
class StageFourTest {
    private val tree: TechTree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    /** The world of the New World screen's defaults (spec 2.11), but small. */
    private fun land(seed: Long, founders: Int = 30, perpetuals: Int = 2): SimState {
        val air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)
        return generateWorld(WorldSpec(seed, 128, 0.45f, 2f, 1f, air, founders, perpetuals), tree)
    }

    private fun Simulation.ok(command: Command): Int {
        val result = apply(command)
        assertEquals(CommandResult.Ok::class, result::class, "${command.javaClass.simpleName}: $result")
        return (result as CommandResult.Ok).newId
    }

    private fun Simulation.refused(command: Command): Refusal = (apply(command) as CommandResult.Refused).reason

    private fun SimState.saved(simulation: Simulation): LoadResult.Loaded {
        val file = ByteArrayOutputStream()
        SaveCodec.write(this, simulation.rngStates(), SaveMeta(0, "0.1.0"), file)
        return SaveCodec.read(file.toByteArray().inputStream(), tree) as LoadResult.Loaded
    }

    private fun SimState.soulOf(human: Int): Soul = souls.single { it.id == humans.soul[humans.slotOf(human)] }

    private fun SimState.perpetuals(): List<Int> = (0 until humans.count).filter { humans.soul[it] >= 0 }.map { humans.id[it] }

    private fun SimState.slotWithSoul(soul: Int): Int = (0 until humans.count).firstOrNull { humans.soul[it] == soul } ?: -1

    private fun SimState.knows(slot: Int, node: Int): Boolean = humans.known[slot * 6 + node / 64] and (1L shl (node % 64)) != 0L

    /** Each soul is in one body, in one womb or in the queue, and nothing else points at a soul. */
    private fun SimState.assertSoulsInPlace() {
        val h = humans
        val held = ArrayList<Int>(soulQueue)
        for (slot in 0 until h.count) {
            if (h.soul[slot] >= 0) held += h.soul[slot]
            for (child in 0 until h.unborn[slot]) if (h.unbornSouls[slot * 2 + child] >= 0) held += h.unbornSouls[slot * 2 + child]
        }
        assertEquals(souls.map { it.id }.sorted(), held.sorted())
    }

    @Test
    fun `the systems run in the order of spec 13_2`() {
        val systems = gameSystems()
        val at = systems.indexOfFirst { it is PerpetualSystem }
        assertTrue(systems.getOrNull(at - 1) is LifecycleSystem, "after the lifecycle")
        assertTrue(systems.getOrNull(at + 1) is MemorySystem, "before the memories")
        assertEquals(11, systems.size)
    }

    @Test
    fun `stage 4 - a Perpetual dies, is born again and uses a skill of the old life`() {
        val s = land(1).also { growLife(it, strict = true) }
        val simulation = newSimulation(s, strict = true)
        val h = s.humans
        assertEquals(2, s.perpetuals().size, "the founders' Perpetuals")
        val old = s.perpetuals().first()
        val soul = s.soulOf(old)
        val cooking = tree.node("cooking")
        val cook = Instinct.entries.size + tree.action("cook").index
        simulation.ok(Command.GrantNode(old, cooking.index))
        repeat(30) { simulation.step() }
        s.pins += old
        val skill = h.skill[h.slotOf(old) * tree.nodes.size + cooking.index]
        val remembered = s.minds.getValue(old).memories.toList()
        assertTrue(remembered.isNotEmpty())

        val died = s.tick
        simulation.ok(Command.Kill(old))
        assertTrue(s.knows(soul, cooking.index))
        s.assertSoulsInPlace()

        // Born again
        while (s.chronicle.none { it.kind == EventKind.REBIRTH && it.other == soul.id }) {
            assertTrue(s.tick < died + 5 * Limits.DAYS_PER_YEAR, "no rebirth in 5 years, with ${h.count} people")
            simulation.step()
        }
        val child = s.chronicle.first { it.kind == EventKind.REBIRTH && it.other == soul.id }.actor
        val slot = h.slotOf(child)
        assertTrue(slot >= 0 && child != old)
        assertEquals(soul.id, h.soul[slot])
        assertTrue(s.knows(slot, cooking.index))
        assertEquals(skill, h.skill[slot * tree.nodes.size + cooking.index])
        assertTrue(s.minds.getValue(child).memories.containsAll(remembered), "every memory of the old life")
        // The star stays with the life, not with the soul (10.6)
        assertEquals(listOf(old), s.pins.toList())
        s.assertSoulsInPlace()

        // And cooks, which takes a body of 6 (7.3)
        var cooked = -1
        while (cooked < 0) {
            assertTrue(s.tick < died + 30 * Limits.DAYS_PER_YEAR, "nobody with the soul cooked in 30 years, with ${h.count} people")
            simulation.step()
            val now = s.slotWithSoul(soul.id)
            if (now >= 0 && h.doing[now].toInt() == cook) cooked = now
        }
        assertTrue(h.id[cooked] != old)
        assertTrue(s.tick - h.bornTick[cooked] >= cooking.minAge * Limits.DAYS_PER_YEAR, "old enough")
        assertTrue(h.bornTick[cooked] > died, "born after the death")
        s.assertSoulsInPlace()
    }

    private fun SimState.knows(soul: Soul, node: Int): Boolean = soul.known[node / 64] and (1L shl (node % 64)) != 0L

    @Test
    fun `every command about Perpetuals succeeds in the game's simulation`() {
        val s = makeState(32)
        s.world.moisture.fill(50)
        val simulation = newSimulation(s, strict = true)
        val h = s.humans

        val placed = simulation.ok(Command.PlaceHuman(200, Sex.F, 40f, perpetual = true))
        assertEquals(20 * Limits.DAYS_PER_YEAR, s.tick - h.bornTick[h.slotOf(placed)], "a Perpetual is placed aged 20 (7.5)")
        assertEquals(listOf(placed), s.perpetuals())

        simulation.ok(Command.SetPerpetual(placed, false))
        assertEquals(0 to emptyList<Int>(), s.souls.size to s.perpetuals())
        simulation.ok(Command.SetPerpetual(placed, true))
        assertEquals(Refusal.ALREADY_SET, simulation.refused(Command.SetPerpetual(placed, true)))
        val soul = s.soulOf(placed).id
        assertEquals(Refusal.SOUL_NOT_WAITING, simulation.refused(Command.RemoveSoul(soul)))

        simulation.ok(Command.Kill(placed))
        simulation.step()
        assertEquals(listOf(soul), s.soulQueue.toList())
        // What the screens say of it: "1 soul is waiting"
        val picture = Snapshot(32)
        simulation.fill(picture)
        assertEquals(listOf(0, 0, 1), listOf(picture.stats.people, picture.stats.perpetuals, picture.stats.waitingSouls))

        simulation.ok(Command.RemoveSoul(soul))
        assertEquals(0 to 0, s.souls.size to s.soulQueue.size)
        repeat(30) { simulation.step() }
    }

    /** Runs to [until], with Perpetuals placed, and later all of them killed, so that some souls are in wombs and some wait. */
    private fun play(s: SimState, simulation: Simulation, until: Int) {
        while (s.tick < until) {
            val h = s.humans
            when (s.tick) {
                GROWN + 10 -> repeat(8) { simulation.ok(Command.PlaceHuman(h.tile[0], Sex.entries[it % 2], 20f, perpetual = true)) }
                GROWN + 1_000 -> s.perpetuals().forEach { simulation.ok(Command.Kill(it)) }
            }
            simulation.step()
        }
    }

    @Test
    fun `saving and loading with Perpetuals and waiting souls changes nothing`() {
        val straight = land(1).also { growLife(it, strict = true) }
        val without = newSimulation(straight, strict = true)
        val half = straight.saved(without).state
        play(straight, without, GROWN + 1_600)

        val first = newSimulation(half, strict = true)
        play(half, first, GROWN + 1_010)
        assertTrue(half.soulQueue.isNotEmpty(), "souls wait")
        assertTrue(half.souls.size > half.soulQueue.size, "and souls are on the way")
        half.assertSoulsInPlace()
        val loaded = half.saved(first)
        val second = newSimulation(loaded.state, loaded.rng, strict = true)
        play(loaded.state, second, GROWN + 1_600)

        assertTrue(straight.chronicle.any { it.kind == EventKind.REBIRTH }, "somebody was born again")
        assertEquals(stateHash(straight), stateHash(loaded.state))
        for ((stream, numbers) in without.rngStates()) assertArrayEquals(numbers, second.rngStates()[stream], "$stream")
        loaded.state.assertSoulsInPlace()
    }

    @Test
    fun `a world saved in stage 3, which had no souls, goes on and can have Perpetuals`() {
        val old = land(1, perpetuals = 0).also { growLife(it, strict = true) }
        val before = newSimulation(old, strict = true)
        repeat(100) { before.step() }
        val loaded = old.saved(before)
        val s = loaded.state
        assertEquals(0, s.souls.size)

        val simulation = newSimulation(s, loaded.rng, strict = true)
        val made = s.humans.id[0]
        simulation.ok(Command.SetPerpetual(made, true))
        simulation.ok(Command.Kill(made))
        while (s.chronicle.none { it.kind == EventKind.REBIRTH }) {
            assertTrue(s.tick < GROWN + 100 + 5 * Limits.DAYS_PER_YEAR, "no rebirth in 5 years, with ${s.humans.count} people")
            simulation.step()
        }
        s.assertSoulsInPlace()
    }

    @Test
    fun `a world saved in stage 1, without life, goes on and a Perpetual can be placed in it`() {
        val old = land(1, founders = 0, perpetuals = 0)
        val before = Simulation(old, listOf(EnvironmentSystem()), emptyList(), NoSigns, DistanceResourceIndex())
        repeat(30) { before.step() }
        old.signs.fill(0)
        val loaded = old.saved(before)
        val s = loaded.state
        val simulation = newSimulation(s, loaded.rng, strict = true)
        val dry = s.world.water.indices.first { s.world.water[it] == 0.toByte() }
        simulation.ok(Command.PlaceHuman(dry, Sex.F, 25f, perpetual = true))
        repeat(30) { simulation.step() }
        s.assertSoulsInPlace()
        assertEquals(1, s.souls.size)
    }

    @Test
    fun `a Perpetual travels to the old home they dream of`() {
        val s = makeState(64, tree)
        s.world.moisture.fill(50)
        val lake = s.addBody()
        for (y in 0 until 64) s.flow(lake, s.tile(8, y))
        val simulation = newSimulation(s, strict = true)
        val h = s.humans
        val here = s.tile(10, 32)
        val home = s.tile(30, 32)
        val dreamer = simulation.ok(Command.PlaceHuman(here, Sex.M, 20f, perpetual = true))
        // Three found a village (4.4), in which nobody needs to look for shelter
        repeat(2) { simulation.ok(Command.PlaceHuman(here, Sex.F, 20f, perpetual = false)) }
        s.minds.getValue(dreamer).memories += Memory(0, EventKind.JOURNEY, -1, home, null, 100, 100f)

        var set = false
        var days = 0
        while (!set && days++ < 30) {
            // The player keeps them well and their village fed, so that only the dream is left to move them
            simulation.ok(Command.Heal(dreamer))
            s.settlements.forEach { simulation.ok(Command.EditSettlement(it.id, SettlementPatch(stock = mapOf(Good.FOOD to 1_000f)))) }
            simulation.step()
            val slot = h.slotOf(dreamer)
            set = h.purpose[slot].toInt() == Purpose.TRAVEL.ordinal && h.target[slot] == home
        }
        assertTrue(set, "no journey to the old home in $days days")
    }

    private object NoSigns : game.perpetual.core.contracts.Signs {
        override fun raise(tile: Int, phenomenon: Int) = Unit

        override fun near(tile: Int): Long = 0

        override fun roll(tick: Int) = Unit
    }

    private companion object {
        const val GROWN = 5 * 365
    }
}
