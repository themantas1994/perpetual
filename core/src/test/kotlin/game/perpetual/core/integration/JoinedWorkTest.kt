package game.perpetual.core.integration

import game.perpetual.core.behaviour.SettlementSystem
import game.perpetual.core.behaviour.lifeModes
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.nature.NatureSystem
import game.perpetual.core.nature.addDefaultSpecies
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Work that only the parts of several assignments do together. */
class JoinedWorkTest {
    private val tree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    private fun Humans.learn(slot: Int, skill: Int, vararg nodes: String) {
        for (id in nodes) {
            val node = tree.node(id).index
            known[slot * 6 + node / 64] = known[slot * 6 + node / 64] or (1L shl (node % 64))
            this.skill[slot * tree.nodes.size + node] = skill.toByte()
        }
    }

    @Test
    fun `whoever can sail crosses a lake that takes days, with the flax left behind`() {
        val s = makeState(64, tree)
        addDefaultSpecies(s)
        // 25 tiles of water from top to bottom, and flax for the sail on this side only
        val lake = s.addBody()
        for (y in 0 until 64) for (x in 20..44) s.flow(lake, s.tile(x, y))
        for (y in 28..36) for (x in 12..18) s.plants[s.tile(x, y) * 24 + FLAX] = 90
        val simulation = newSimulation(s, strict = true)
        val sailors = List(20) {
            s.makeHuman { slot ->
                tile[slot] = s.tile(19, 32)
                learn(slot, 100, "sail")
            }
        }
        // They found their village on the first day, and set out from it on the next
        simulation.step()
        for (id in sailors) {
            val slot = s.humans.slotOf(id)
            s.humans.tile[slot] = s.tile(19, 32)
            s.humans.purpose[slot] = Purpose.TRAVEL.ordinal.toByte()
            s.humans.action[slot] = tree.action("sail").index.toShort()
            s.humans.target[slot] = s.tile(47, 32)
        }
        val landed = HashMap<Int, Int>()
        val sailed = HashMap<Int, Int>()
        val sail = Instinct.entries.size + tree.action("sail").index
        repeat(8) { day ->
            simulation.step()
            for (id in sailors) {
                val slot = s.humans.slotOf(id)
                if (slot < 0) continue
                if (s.humans.doing[slot].toInt() == sail) sailed.merge(id, 1, Int::plus)
                if (s.humans.tile[slot] % 64 > 44) landed.putIfAbsent(id, day)
            }
        }
        // 0,004 / E a day is the chance to drown: one of 20 at most
        assertTrue(landed.size >= 19, "${landed.size} of 20 landed")
        assertTrue(landed.values.all { it in 2..5 }, "$landed")
        assertTrue(landed.keys.all { sailed.getValue(it) >= 2 }, "each day at sea is a day of sailing: $sailed")
    }

    /** People far from each other, each with a hungry great cat beside them, for many days. Returns how often one was hurt. */
    private fun injuries(village: SimState.(TileIndex) -> Settlement? = { null }, patch: Humans.(Int) -> Unit = {}): Int {
        val s = makeState(128, tree)
        addDefaultSpecies(s)
        s.world.moisture.fill(50)
        for (t in 0 until s.world.tiles) s.supplyStone(t)
        val places = List(36) { s.tile(10 + it % 6 * 20, 10 + it / 6 * 20) }
        for (place in places) {
            val town = s.village(place)
            s.makeHuman { slot ->
                tile[slot] = place
                settlement[slot] = town?.id ?: -1
                patch(slot)
            }
        }
        val ctx = makeContext(7, s).also { it.resources.distances[ResourceTag.STONE] = 0 }
        val system = NatureSystem()
        var hurt = 0
        repeat(900) {
            s.animals.count = 0
            for (place in places) {
                val slot = s.animals.add(s.nextId++)
                s.animals.species[slot] = CAT
                s.animals.tile[slot] = place + 2
                s.animals.energy[slot] = 10f
                s.animals.health[slot] = 100f
                s.animals.temper[slot] = 9f
                s.animalSpecies[CAT.toInt()].tolerance.copyInto(s.animals.tolerance, slot * 5)
            }
            system.update(s, ctx)
            hurt += s.events.count { it.kind == EventKind.INJURY }
            s.events.clear()
            s.humans.health.fill(100f, 0, s.humans.count)
            s.tick++
        }
        return hurt
    }

    private fun SimState.supplyStone(t: TileIndex) {
        supply[t] = supply[t] or (1 shl ResourceTag.STONE.ordinal)
    }

    @Test
    fun `arms and guards that people really have make the animals hit less often`() {
        val bare = injuries()
        val armed = injuries { slot -> learn(slot, 100, "throwing") }
        assertTrue(bare > 60, "$bare hits")
        assertTrue(armed < 0.8 * bare, "$armed hits on those who throw stones, $bare on the others")

        // A wall that a day of `fortify` began and the rule of GUARD finished
        val guarded = injuries(village = { home ->
            val town = Settlement(nextId++, "Ford", home, 0, -1, 0, 0, FloatArray(Good.entries.size) { 500f }, false, 0f, 0f)
            settlements += town
            val guard = humans.slotOf(
                makeHuman { slot ->
                    tile[slot] = home
                    settlement[slot] = town.id
                },
            )
            val ctx = makeContext(1, this)
            val fortify = tree.action("fortify")
            val rule = lifeModes.getValue(Mode.GUARD)
            repeat(30) {
                rule.work(this, guard, fortify, 8f, ctx)
                SettlementSystem().update(this, ctx)
                tick++
            }
            tick = 0
            events.clear()
            // Only the wall stays
            humans.remove(guard)
            town
        })
        assertTrue(guarded < 0.6 * bare, "$guarded hits behind walls, $bare without")
    }

    private companion object {
        const val FLAX = 9
        const val CAT: Byte = 9
    }
}
