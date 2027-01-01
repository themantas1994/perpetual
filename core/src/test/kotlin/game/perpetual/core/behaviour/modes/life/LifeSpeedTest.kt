package game.perpetual.core.behaviour.life

import com.sun.management.ThreadMXBean
import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * The time and the bytes of these rules alone with 10,000 people and 20,000 animals on the largest map: every day each person asks
 * `canStart` of one action and works at it, and a third of them ask `canStart` and `target` of everything they know for food, water
 * and health. That is the worst case, 10 to 30 times as often as `BehaviourSystem` asks, so that a question which costs more in a
 * larger settlement shows. The parts that others build are cheap stand-ins.
 */
class LifeSpeedTest {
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

    /** Effect by skill and tier, reach by the nodes of spec 4.5. Nothing else is done. */
    private class Stubs : LifeParts {
        private val reaching = listOf("jet-engine", "railway", "keel-ship", "wheel").map { realTree.node(it).index }.toIntArray()

        override fun effect(s: SimState, slot: Int, a: ActionDef): Float =
            (1f + a.tier / 2f) * (0.5f + s.humans.skill[slot * s.tree.nodes.size + a.givenBy] / 100f)

        override fun reachOf(s: SimState, slot: Int): Int = when {
            knows(s, slot, reaching[0]) -> s.world.side
            knows(s, slot, reaching[1]) -> 60
            knows(s, slot, reaching[2]) -> 25
            knows(s, slot, reaching[3]) -> 10
            else -> 5
        }

        override fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext): Boolean = false

        override fun handle(s: SimState, slot: Int, tile: Int) = Unit

        override fun meet(s: SimState, a: Int, b: Int) = Unit

        override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = Unit
    }

    private class Crowd(towns: Int, nodeCount: Int) {
        val s: SimState
        val ctx: Context
        private val parts = Stubs()
        private val byMode = lifeRules(parts)

        /** The rules by mode ordinal, as `BehaviourSystem` keeps them. */
        private val rules = Array(Mode.entries.size) { byMode[Mode.entries[it]] }

        /** All life actions that everyone knows, and of these the ones for food, water and health. */
        val known: List<ActionDef>
        val planned: List<ActionDef>
        private val plants: ByteArray
        private val deer: Int

        init {
            val gate = SpeedGate.state(people = 0)
            s = SimState(WorldSpec(1, SpeedGate.SIDE, 0.45f, 2f, 1f, defaultAir, 0, 0), realTree)
            s.tick = 200
            // Ids past 127, which Java does not keep ready made
            s.nextId = 100_000
            s.world.materials += gate.world.materials
            s.world.bodies += gate.world.bodies
            gate.world.water.copyInto(s.world.water)
            gate.world.moisture.copyInto(s.world.moisture)
            s.plantSpecies += gate.plantSpecies
            s.plantSpecies += PlantSpecies(
                1, "Tree", 0, 0.1f, 9f, 7f, 0f, 0f, Habitat.LAND, floatArrayOf(0f, 10f, 0f, 10f, 10f), true,
            )
            gate.plants.copyInto(s.plants)
            val rng = createRng(1, Stream.WORLD_GEN)
            val side = s.world.side
            for (t in 0 until s.world.tiles) {
                if (s.world.water[t].toInt() == 0 && rng.int(5) == 0) s.plants[t * 24 + 1] = 60
            }
            plants = s.plants.copyOf()
            val across = StrictMath.ceil(StrictMath.sqrt(towns.toDouble())).toInt()
            val kit = IntArray(towns)
            repeat(towns) { i ->
                var home = (i / across * 2 + 1) * side / (2 * across) * side + (i % across * 2 + 1) * side / (2 * across)
                home += 12 - home % 32
                val town = game.perpetual.core.contracts.Settlement(
                    s.nextId++, "Ford $i", home, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f,
                )
                s.settlements += town
                kit[i] = home
            }
            val nodes = realTree.nodes.sortedBy { it.era }.take(nodeCount)
            repeat(SpeedGate.PEOPLE) { i ->
                val town = s.settlements[i % towns]
                s.makeHuman { slot ->
                    settlement[slot] = town.id
                    val x = (town.home % side + rng.int(11) - 5).coerceIn(0, side - 1)
                    val y = (town.home / side + rng.int(11) - 5).coerceIn(0, side - 1)
                    tile[slot] = if (s.world.water[y * side + x].toInt() == 0) y * side + x else town.home
                    sex[slot] = rng.int(2).toByte()
                    bornTick[slot] = s.tick - rng.int(70 * 365)
                    for (node in nodes) {
                        known[slot * 6 + node.index / 64] = known[slot * 6 + node.index / 64] or (1L shl (node.index % 64))
                        skill[slot * realTree.nodes.size + node.index] = rng.int(100).toByte()
                    }
                }
            }
            s.strains[0] = Strain(0, "Pox", Route.CONTACT, 0.1f, 0.1f, 10, 700, 0)
            val land = s.addSpecies("Deer", Habitat.LAND, size = 5f, temper = 3f)
            val fish = s.addSpecies("Trout", Habitat.WATER, size = 2f, temper = 1f)
            val rivers = (0 until s.world.tiles).filter { s.world.water[it].toInt() != 0 }
            repeat(18_000) { s.animal(land, rng.int(s.world.tiles)) }
            repeat(2_000) { s.animal(fish, rivers[rng.int(rivers.size)]) }
            deer = land
            ctx = Context(s.events)
            ctx.resources.rebuild(s)
            val given = nodes.flatMap { it.gives.toList() }.toSet()
            known = realTree.actions.filter { it.index in given && byMode.containsKey(it.mode) }
            planned = known.filter { it.serves == Purpose.FOOD || it.serves == Purpose.WATER || it.serves == Purpose.HEALTH }
        }

        private fun SimState.addSpecies(name: String, habitat: Habitat, size: Float, temper: Float): Int {
            val id = animalSpecies.size
            animalSpecies += game.perpetual.core.contracts.AnimalSpecies(
                id, name, 0, IntArray(0), IntArray(0), size, temper, 4, 1, 100, 300, 3000, habitat, false, 0.1f,
                floatArrayOf(0f, 10f, 0f, 10f, 10f), true,
            )
            return id
        }

        private fun SimState.animal(species: Int, at: Int) {
            val slot = animals.add(nextId++)
            animals.species[slot] = species.toByte()
            animals.tile[slot] = at
            animals.health[slot] = 100f
            animals.temper[slot] = animalSpecies[species].temper
        }

        /** What happens between two days, so that there is always something to do. */
        fun night() {
            s.tick++
            val h = s.humans
            for (town in s.settlements) {
                town.turnDay(s.tick)
                val members = SpeedGate.PEOPLE / s.settlements.size
                for (good in Good.entries) if (town.stock[good.ordinal] < members) town.stock[good.ordinal] += members / 4f
            }
            for (i in plants.indices) if (s.plants[i] < plants[i]) s.plants[i]++
            for (slot in 0 until h.count) {
                if (slot % 10 == 0) h.health[slot] = 60f
                if (slot % 20 == 0) h.infection[slot] = 0
                if (slot % 50 == 0) h.dueTick[slot] = s.tick + 10
                if (slot % 7 == s.tick % 7) h.clothing[slot] = 0f
            }
            while (s.animals.count < 20_000) s.animal(deer, (s.nextId * 7919) % s.world.tiles)
            s.events.clear()
        }

        fun planOf(slot: Int): Boolean = slot % 3 == s.tick % 3

        /** A day of everyone's calls. */
        fun day() {
            val count = s.humans.count
            for (slot in 0 until count) {
                if (planOf(slot)) {
                    for (i in planned.indices) {
                        val a = planned[i]
                        val rule = checkNotNull(rules[a.mode.ordinal])
                        rule.canStart(s, slot, a, ctx)
                        rule.target(s, slot, a, ctx)
                    }
                }
                val a = known[(slot + s.tick) % known.size]
                val rule = checkNotNull(rules[a.mode.ordinal])
                if (rule.canStart(s, slot, a, ctx)) rule.work(s, slot, a, parts.effect(s, slot, a), ctx)
            }
        }

        /** As [day], and the nanoseconds of each mode added up in [by], the timer's own cost included. */
        fun timedDay(by: LongArray) {
            fun add(mode: Mode, from: Long) {
                by[mode.ordinal] += System.nanoTime() - from
            }
            for (slot in 0 until s.humans.count) {
                if (planOf(slot)) {
                    for (a in planned) {
                        val rule = checkNotNull(rules[a.mode.ordinal])
                        val from = System.nanoTime()
                        rule.canStart(s, slot, a, ctx)
                        rule.target(s, slot, a, ctx)
                        add(a.mode, from)
                    }
                }
                val a = known[(slot + s.tick) % known.size]
                val rule = checkNotNull(rules[a.mode.ordinal])
                val from = System.nanoTime()
                if (rule.canStart(s, slot, a, ctx)) rule.work(s, slot, a, parts.effect(s, slot, a), ctx)
                add(a.mode, from)
            }
        }
    }

    @Test
    fun `the rules of a day of 10,000 people take little time and hardly allocate`() {
        val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        val faults = ArrayList<String>()
        for (nodes in intArrayOf(100, 323)) {
            for (towns in intArrayOf(170, 5)) {
                val crowd = Crowd(towns, nodes)
                repeat(WARM) {
                    crowd.day()
                    crowd.night()
                }
                val times = DoubleArray(MEASURED)
                var bytes = 0L
                for (day in 0 until MEASURED) {
                    val before = bean.getThreadAllocatedBytes(thread)
                    val start = bean.currentThreadCpuTime
                    crowd.day()
                    times[day] = (bean.currentThreadCpuTime - start) / 1e6
                    bytes += bean.getThreadAllocatedBytes(thread) - before
                    crowd.night()
                }
                times.sort()
                val median = times[MEASURED / 2]
                val perDay = bytes / MEASURED
                val by = LongArray(Mode.entries.size)
                repeat(TIMED) {
                    crowd.timedDay(by)
                    crowd.night()
                }
                val modes = Mode.entries.filter { by[it.ordinal] > 0 }.sortedByDescending { by[it.ordinal] }
                    .joinToString { "%s %.2f".format(it.name, by[it.ordinal] / 1e6 / TIMED) }
                println(
                    "%d nodes (%d actions), %d towns: median %.2f ms, worst %.2f ms, %,d bytes a tick".format(
                        nodes,
                        crowd.known.size,
                        towns,
                        median,
                        times[MEASURED - 1],
                        perDay,
                    ),
                )
                println("  ms a tick by mode, with the cost of the timer: $modes")
                if (median >= MOST_MS) faults += "$nodes nodes, $towns towns: $median ms"
                if (perDay >= MOST_BYTES) faults += "$nodes nodes, $towns towns: $perDay bytes"
            }
        }
        assertTrue(faults.isEmpty(), faults.joinToString())
    }

    private companion object {
        const val WARM = 40
        const val MEASURED = 40
        const val TIMED = 10

        /** As in `PeopleSpeedTest`: a guard against a fault of another order, not an aim. A busy computer takes up to 30 ms. */
        const val MOST_MS = 60.0
        const val MOST_BYTES = 10_000
    }
}
