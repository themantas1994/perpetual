package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.engine.createRng
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.build
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/** 10,000 people who know 100 nodes each and 20,000 animals on the largest map (spec 12.5). Its share of a tick is 12 ms on the phone. */
class PeopleSpeedTest {
    /** [towns] settlements on a grid, with homes, food and work for all; the map is that of the speed gate, with the game's tree. */
    private fun crowd(towns: Int): SimState {
        val gate = SpeedGate.state(people = 0)
        val s = SimState(WorldSpec(1, SpeedGate.SIDE, 0.45f, 2f, 1f, defaultAir, 0, 0), shippedTree)
        s.world.materials += gate.world.materials
        s.world.bodies += gate.world.bodies
        gate.world.water.copyInto(s.world.water)
        gate.world.moisture.copyInto(s.world.moisture)
        s.plantSpecies += gate.plantSpecies
        gate.plants.copyInto(s.plants)
        val rng = createRng(1, Stream.WORLD_GEN)
        val side = s.world.side
        val across = StrictMath.ceil(StrictMath.sqrt(towns.toDouble())).toInt()
        repeat(towns) { i ->
            var home = (i / across * 2 + 1) * side / (2 * across) * side + (i % across * 2 + 1) * side / (2 * across)
            // 4 tiles from one of the rivers
            home += 12 - home % 32
            s.town(home, food = 10_000f / towns * (rng.int(12) + 1)).also { it.stock[Good.TOOLS.ordinal] = 40f * rng.float() }
            repeat(5) { s.build(SiteType.TOWER, home + it * side) }
        }
        val nodes = shippedTree.nodes.sortedBy { it.era }.take(100)
        repeat(SpeedGate.PEOPLE) { i ->
            val town = s.settlements[i % towns]
            s.person(town.home, town) { slot ->
                val x = (town.home % side + rng.int(11) - 5).coerceIn(0, side - 1)
                val y = (town.home / side + rng.int(11) - 5).coerceIn(0, side - 1)
                if (s.world.water[y * side + x].toInt() == 0) tile[slot] = y * side + x
                sex[slot] = rng.int(2).toByte()
                age(slot, rng.int(70).toFloat())
                for (t in 0 until 8) traits[slot * 8 + t] = rng.float()
                for (node in nodes) learn(slot, node.id, skill = rng.int(100))
                need(slot, Need.HUNGER, rng.float() * 40f)
                if (i % 10 == 0) health[slot] = 60f
            }
        }
        val deer = s.addAnimalSpecies(size = 5f)
        val wolf = s.addAnimalSpecies(size = 4f)
        s.animalSpecies[wolf].eatsAnimals = intArrayOf(deer)
        repeat(20_000) { s.animals.energy[s.addAnimal(if (it % 16 == 0) wolf else deer, rng.int(s.world.tiles))] = rng.float() * 100f }
        return s
    }

    /** Work close to where people are. One time in eight there is none, and they have to think again. */
    private class BusyRule : ModeRule {
        override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = (slot + a.index + s.tick) % 8 != 0

        override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
            val town = s.settlement(s.humans.settlement[slot]) ?: return s.humans.tile[slot]
            return (town.home + (slot + a.index) % 5 - 2).coerceIn(0, s.world.tiles - 1)
        }

        override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) = Unit
    }

    /** Median and worst milliseconds of processor time of a day, and the bytes it allocates. */
    private fun measure(s: SimState): Triple<Double, Double, Long> {
        val parts = SilentParts()
        val ctx = s.mapContext()
        val rule = BusyRule()
        val behaviour = BehaviourSystem(Mode.entries.associateWith { rule }, parts)
        val settlements = SettlementSystem(parts)
        val times = ArrayList<Double>()
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        var bytes = 0L
        repeat(150) { day ->
            val from = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            behaviour.update(s, ctx)
            settlements.update(s, ctx)
            val end = bean.currentThreadCpuTime
            if (day >= 90) {
                times += (end - start) / 1e6
                bytes += bean.currentThreadAllocatedBytes - from
            }
            val h = s.humans
            for (slot in 0 until h.count) {
                h.need(slot, Need.HUNGER, minOf(100f, h.need(slot, Need.HUNGER) + 14f))
                h.need(slot, Need.THIRST, minOf(100f, h.need(slot, Need.THIRST) + 34f))
                if (h.health[slot] <= 0f) h.health[slot] = 50f
            }
            for (town in s.settlements) town.stock[Good.FOOD.ordinal] = maxOf(town.stock[Good.FOOD.ordinal], 60_000f / s.settlements.size)
            s.tick++
        }
        times.sort()
        return Triple(times[times.size / 2], times.last(), bytes / 60)
    }

    @Test
    fun `a day of 10,000 people takes a few milliseconds and hardly allocates`() {
        for (towns in listOf(170, 5)) {
            val (median, worst, bytes) = measure(crowd(towns))
            println("$towns settlements: median %.1f ms, worst %.1f ms, %,d bytes a day".format(median, worst, bytes))
            // A phone is slower than this computer, which may be busy with other builds: this guards against a fault of another order
            assertTrue(median < 60, "$towns settlements: $median ms")
            assertTrue(bytes < 200_000, "$towns settlements: $bytes bytes")
        }
    }
}
