package game.perpetual.core.behaviour

import game.perpetual.core.behaviour.craft.BuiltCraftParts
import game.perpetual.core.behaviour.craft.CraftParts
import game.perpetual.core.behaviour.craft.craftRules
import game.perpetual.core.behaviour.life.BuiltLifeParts
import game.perpetual.core.behaviour.life.LifeParts
import game.perpetual.core.behaviour.life.lifeRules
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.build
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * 10,000 people and 20,000 animals on the largest map (spec 12.5), choosing, walking and working with the rules of the game. Each
 * person knows 100 nodes or the whole tree and remembers 40 things.
 *
 * Times are the processor time of this thread, and are given in steps of the first speed gate too, run here in the same process: a
 * machine that is slower or busy makes both longer. One step of the gate is 1.43 ms on the owner's phone.
 */
class PeopleSpeedTest {
    private class Quiet : Signs {
        override fun raise(tile: TileIndex, phenomenon: Int) = Unit

        override fun near(tile: TileIndex): Long = 0

        override fun roll(tick: Tick) = Unit
    }

    private class Context(override val events: MutableList<SimEvent>) : SimContext {
        override val signs = Quiet()
        override val resources = DistanceResourceIndex()
        private val streams = Stream.entries.map { createRng(1, it) }

        override fun rng(stream: Stream) = streams[stream.ordinal]
    }

    /** The game's own, but for practising, learning and teaching, which are B11's and not built yet. */
    private object Untaught : OtherParts by BuiltParts {
        override fun practise(s: SimState, slot: Int, node: Int, days: Float) = Unit
    }

    private object UntaughtLife : LifeParts by BuiltLifeParts {
        override fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext) = false
    }

    private object UntaughtCraft : CraftParts by BuiltCraftParts {
        override fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext) = false

        override fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext) = -1

        override fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext) = false
    }

    /** [towns] settlements on a grid, with homes, food and work for all; the map is that of the speed gate, with the game's tree. */
    private fun crowd(towns: Int, nodeCount: Int): SimState {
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
        val nodes = shippedTree.nodes.sortedBy { it.era }.take(nodeCount)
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
            // Things that happened round home, good and bad, some of which keep people away
            val memories = ArrayList<Memory>(MEMORIES)
            repeat(MEMORIES) {
                val x = (town.home % side + rng.int(21) - 10).coerceIn(0, side - 1)
                val y = (town.home / side + rng.int(21) - 10).coerceIn(0, side - 1)
                memories += Memory(0, EventKind.INJURY, -1, y * side + x, null, (rng.int(201) - 100).toByte(), 50f)
            }
            s.minds[s.humans.id[s.humans.count - 1]] = Mind(memories, ArrayList(), IntArray(0))
        }
        val deer = s.addAnimalSpecies(size = 5f)
        val wolf = s.addAnimalSpecies(size = 4f)
        s.animalSpecies[wolf].eatsAnimals = intArrayOf(deer)
        repeat(20_000) { s.animals.energy[s.addAnimal(if (it % 16 == 0) wolf else deer, rng.int(s.world.tiles))] = rng.float() * 100f }
        return s
    }

    private val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    /** The median milliseconds of one step of the speed gate. */
    private fun gate(): Double {
        val simulation = SpeedGate.simulation()
        repeat(40) { simulation.step() }
        val times = DoubleArray(60) {
            val start = bean.currentThreadCpuTime
            simulation.step()
            (bean.currentThreadCpuTime - start) / 1e6
        }
        times.sort()
        return times[times.size / 2]
    }

    /** Median and worst milliseconds of processor time of a day, and the bytes it allocates. */
    private fun measure(s: SimState): Triple<Double, Double, Long> {
        val ctx = Context(s.events)
        ctx.resources.rebuild(s)
        val behaviour = BehaviourSystem(lifeRules(UntaughtLife) + craftRules(UntaughtCraft), Untaught)
        val settlements = SettlementSystem(Untaught)
        val times = ArrayList<Double>()
        var bytes = 0L
        repeat(WARM + MEASURED) { day ->
            val from = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            behaviour.update(s, ctx)
            settlements.update(s, ctx)
            val end = bean.currentThreadCpuTime
            if (day >= WARM) {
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
            s.events.clear()
            s.tick++
        }
        times.sort()
        return Triple(times[times.size / 2], times.last(), bytes / MEASURED)
    }

    @Test
    fun `a day of 10,000 people takes a few milliseconds and hardly allocates`() {
        val step = gate()
        val faults = ArrayList<String>()
        for (nodes in intArrayOf(100, 323)) {
            for (towns in intArrayOf(170, 5)) {
                val (median, worst, bytes) = measure(crowd(towns, nodes))
                println(
                    "%d nodes, %d settlements: median %.1f ms = %.1f gates of %.2f ms, worst %.1f ms, %,d bytes a day"
                        .format(nodes, towns, median, median / step, step, worst, bytes),
                )
                if (median >= MOST_MS) faults += "$nodes nodes, $towns settlements: $median ms"
                if (bytes >= MOST_BYTES) faults += "$nodes nodes, $towns settlements: $bytes bytes"
            }
        }
        assertTrue(faults.isEmpty(), faults.joinToString())
    }

    private companion object {
        const val WARM = 90
        const val MEASURED = 60
        const val MEMORIES = 40

        /** A guard against a fault of another order, not an aim: a phone is slower than this computer, which may be busy. */
        const val MOST_MS = 60.0
        const val MOST_BYTES = 150_000
    }
}
