package game.perpetual.core.behaviour.craft

import com.sun.management.ThreadMXBean
import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * What the craft rules cost in a tick with 10,000 people on a map of 256 x 256, called as the behaviour system would: each person
 * asks about one action and works at it, and a third of them ask about all that they know before they plan.
 *
 * The walker asks the three travel functions too, which are timed apart: once a tick for half of all people.
 *
 * The limit of time is that of `PeopleSpeedTest`, far above what is measured: thread time rises on a loaded or slower machine, so
 * it guards against a fault of another order and nothing else. The limit of bytes leaves the objects of new records out, as the
 * rule fixes their number. They do count in the 200 KB a tick of spec 9.8, which exempts only memories and events, and the whole
 * has been 13.5 KB at most.
 */
class CraftSpeedTest {
    private val names = arrayOf("100 nodes, 170 towns", "100 nodes, 5 towns", "323 nodes, 170 towns", "323 nodes, 5 towns")

    @Test
    fun `a crowd that knows 100 nodes in 170 settlements`() = measure(names[0], 100, 170)

    @Test
    fun `a crowd that knows 100 nodes in 5 settlements`() = measure(names[1], 100, 5)

    @Test
    fun `a crowd that knows the whole tree in 170 settlements`() = measure(names[2], 323, 170)

    @Test
    fun `a crowd that knows the whole tree in 5 settlements`() = measure(names[3], 323, 5)

    /** Answers as the behaviour system would, without allocating. */
    private class Plain(private val side: Int) : CraftParts {
        override fun effect(s: SimState, slot: Int, a: ActionDef): Float = 2f

        override fun reachOf(s: SimState, slot: Int): Int = if (s.humans.known[slot * 6 + 4] != 0L) side else 10

        override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = s.knowsNode(slot, a.givenBy)

        override fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean = false

        override fun handle(s: SimState, slot: Int, tile: Int) = Unit

        override fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int = 0

        override fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean = true
    }

    private class Crowd(nodes: Int, towns: Int) {
        val side = 256
        val s: SimState = makeState(side = side, tree = craftTree)
        val ctx: SimContext
        val parts = Plain(side)
        val rules = craftRules(parts)
        val actions: Array<ActionDef>
        val rule: Array<ModeRule>

        init {
            val rng = createRng(3, Stream.WORLD_GEN)
            land(s, rng)
            val across = StrictMath.ceil(StrictMath.sqrt(towns.toDouble())).toInt()
            val step = side / across
            repeat(towns) { i ->
                val home = (i / across * step + step / 2) * side + i % across * step + step / 2
                s.world.water[home] = 0
                val town = Settlement(s.nextId++, "Town $i", home, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f)
                town.stock.fill(1_000f)
                s.settlements += town
            }
            val known = firstNodes(nodes)
            s.nextId = 100_000
            repeat(10_000) { i ->
                val town = s.settlements[i % towns]
                val id = s.makeHuman { slot ->
                    settlement[slot] = town.id
                    val x = (town.home % side + rng.int(5) - 2).coerceIn(0, side - 1)
                    val y = (town.home / side + rng.int(5) - 2).coerceIn(0, side - 1)
                    tile[slot] = y * side + x
                }
                val slot = s.humans.slotOf(id)
                for (node in known) s.learnNode(slot, node)
                s.humans.skill[slot * craftTree.nodes.size + known[rng.int(known.size)]] = 50
            }
            repeat(2_000) {
                val home = s.settlements[it % towns].home
                s.records += Record(s.nextId++, known[it % known.size], home, 0, RecordMaterial.CLAY, 1, 0, 1f + rng.float() * 99)
            }
            val index = DistanceResourceIndex()
            index.rebuild(s)
            val streams = Stream.entries.map { createRng(1, it) }
            ctx = object : SimContext {
                override val signs = FakeSigns()
                override val resources = index
                override val events = s.events

                override fun rng(stream: Stream) = streams[stream.ordinal]
            }
            actions = craftTree.actions.filter { it.mode in rules.keys && it.givenBy in known }.toTypedArray()
            rule = Array(actions.size) { rules.getValue(actions[it].mode) }
        }

        fun nextDay() {
            s.tick++
            s.events.clear()
            for (i in s.settlements.indices) s.settlements[i].turnDay(s.tick)
            for (i in 0 until s.humans.count) s.humans.health[i] = 100f
        }

        private fun work(slot: Int, k: Int) {
            if (rule[k].canStart(s, slot, actions[k], ctx)) rule[k].work(s, slot, actions[k], 2f, ctx)
        }

        private fun ask(slot: Int, k: Int): Int =
            if (rule[k].canStart(s, slot, actions[k], ctx)) rule[k].target(s, slot, actions[k], ctx) else -1

        fun day(): Int {
            var seen = 0
            for (slot in 0 until s.humans.count) {
                work(slot, (slot + s.tick) % actions.size)
                if (slot % 3 == 0) for (k in actions.indices) seen += ask(slot, k)
            }
            return seen
        }

        /** The same calls, one mode after the other, so that each can be timed without a clock read for every call. */
        fun dayByMode(nanos: LongArray, bytes: LongArray, counter: ThreadMXBean, thread: Long): Int {
            var seen = 0
            for (mode in Mode.entries) {
                val before = counter.getThreadAllocatedBytes(thread)
                val start = System.nanoTime()
                for (slot in 0 until s.humans.count) {
                    val own = (slot + s.tick) % actions.size
                    if (actions[own].mode == mode) work(slot, own)
                    if (slot % 3 == 0) for (k in actions.indices) if (actions[k].mode == mode) seen += ask(slot, k)
                }
                nanos[mode.ordinal] += System.nanoTime() - start
                bytes[mode.ordinal] += counter.getThreadAllocatedBytes(thread) - before
            }
            return seen
        }
    }

    private fun measure(name: String, nodes: Int, towns: Int) {
        val crowd = Crowd(nodes, towns)
        val counter = ManagementFactory.getThreadMXBean() as ThreadMXBean
        val thread = Thread.currentThread().id
        var seen = 0
        repeat(40) {
            crowd.nextDay()
            seen += crowd.day()
        }
        val nanos = LongArray(30)
        val bytes = LongArray(30)
        val busy = LongArray(30)
        val firstId = crowd.s.nextId
        for (i in nanos.indices) {
            crowd.nextDay()
            val before = counter.getThreadAllocatedBytes(thread)
            val start = System.nanoTime()
            val cpu = counter.currentThreadCpuTime
            seen += crowd.day()
            busy[i] = counter.currentThreadCpuTime - cpu
            nanos[i] = System.nanoTime() - start
            bytes[i] = counter.getThreadAllocatedBytes(thread) - before
        }
        // Records are saved data, one per 10 writer-days over E by the rule, and cannot be had without their objects
        val written = (crowd.s.nextId - firstId) / nanos.size
        val byMode = LongArray(Mode.entries.size)
        val bytesByMode = LongArray(Mode.entries.size)
        repeat(20) {
            crowd.nextDay()
            seen += crowd.dayByMode(byMode, bytesByMode, counter, thread)
        }
        val travel = travel(crowd, counter, thread)
        println(travel.report(name))
        nanos.sort()
        busy.sort()
        val wall = nanos[nanos.size / 2] / 1e6
        // The time that the thread was running, which other work on the machine hardly changes
        val ms = busy[busy.size / 2] / 1e6
        val perTick = bytes.sum() / bytes.size
        val rest = perTick - written * RECORD_BYTES
        println(
            "$name: ${"%.2f".format(ms)} ms of the thread a tick (${"%.2f".format(wall)} by the clock), " +
                "$perTick bytes a tick, of which $written records of $RECORD_BYTES bytes, " +
                "$rest without them, ${crowd.actions.size} actions ($seen)",
        )
        // The cost of the loop alone, which a mode without actions shows
        val idle = byMode[Mode.FARM.ordinal]
        println(
            crowd.rules.keys.sortedByDescending { byMode[it.ordinal] }.joinToString {
                "$it ${"%.2f".format((byMode[it.ordinal] - idle) / 20 / 1e6)} ms ${bytesByMode[it.ordinal] / 20} B"
            },
        )
        assertTrue(rest < 10_000) { "$rest bytes a tick beside the records" }
        assertTrue(ms < MOST_MS) { "$ms ms a tick" }
        assertTrue(travel.bytes < 10_000) { "${travel.bytes} bytes a tick in the travel functions" }
    }

    private class Travel(val ms: Double, val bytes: Long, val faster: Int, val afloat: Int) {
        fun report(name: String) = "$name, travel: ${"%.2f".format(ms)} ms of the thread a tick, $bytes bytes, " +
            "$faster faster than on foot and $afloat able to cross water"
    }

    /** The median over 20 ticks of asking all three for every second person, as the walker does for those who set out. */
    private fun travel(crowd: Crowd, counter: ThreadMXBean, thread: Long): Travel {
        val s = crowd.s
        val busy = LongArray(20)
        var bytes = 0L
        var faster = 0
        var afloat = 0
        for (i in busy.indices) {
            crowd.nextDay()
            faster = 0
            afloat = 0
            val before = counter.getThreadAllocatedBytes(thread)
            val cpu = counter.currentThreadCpuTime
            for (slot in 0 until s.humans.count step 2) {
                if (landSpeedFactor(s, slot, crowd.ctx, crowd.parts) > 1f) faster++
                if (waterSpeed(s, slot, crowd.ctx, crowd.parts) > 0f && waterRange(s, slot, crowd.ctx, crowd.parts) > 0) afloat++
            }
            busy[i] = counter.currentThreadCpuTime - cpu
            bytes += counter.getThreadAllocatedBytes(thread) - before
        }
        busy.sort()
        return Travel(busy[busy.size / 2] / 1e6, bytes / busy.size, faster, afloat)
    }

    private companion object {
        const val MOST_MS = 60

        /** A [Record] on a 64-bit JVM with compressed pointers: a header of 12 and 8 fields of 4. */
        const val RECORD_BYTES = 48

        /** The first [count] nodes by era whose earlier nodes are among them. */
        fun firstNodes(count: Int): IntArray {
            val chosen = LinkedHashSet<Int>()
            val byEra = craftTree.nodes.sortedWith(compareBy({ it.era }, { it.index }))
            while (chosen.size < count) {
                val next = byEra.first { node ->
                    node.index !in chosen && node.knowledge.all { it in chosen } &&
                        node.knowledgeAny.all { choice -> choice.any { it in chosen } }
                }
                chosen += next.index
            }
            return chosen.toIntArray()
        }

        /** Loam with patches of hard rock, sand and every mineral, a few rivers and woods. */
        fun land(s: SimState, rng: game.perpetual.core.contracts.Rng) {
            val world = s.world
            val side = world.side
            world.moisture.fill(50)
            fun material(hardness: Float, fertility: Float, deposit: Int) {
                val id = world.materials.size
                val richness = FloatArray(Deposit.entries.size)
                if (deposit >= 0) richness[deposit] = 8f
                world.materials += Material(id, "Rock $id", 0, hardness, 0f, fertility, 0f, 0f, richness)
                repeat(if (deposit >= 0) 12 else 40) {
                    val x = rng.int(side - 8)
                    val y = rng.int(side - 8)
                    for (dy in 0 until 6) for (dx in 0 until 6) world.material[(y + dy) * side + x + dx] = id.toByte()
                }
            }
            material(8f, 0f, -1)
            material(1f, 1f, -1)
            material(2.5f, 4f, -1)
            for (deposit in Deposit.entries) material(6f, 0f, deposit.ordinal)
            world.bodies += WaterBody(1, "River", WaterKind.RIVER, 0f, 0f, 1f, 6f)
            for (x in 20 until side step 40) for (y in 0 until side) world.water[y * side + x] = 1
            s.plantSpecies +=
                PlantSpecies(
                    0, "Tree", 0, 0.1f, 9f, 2f, 1f, 0f, game.perpetual.core.contracts.Habitat.LAND,
                    floatArrayOf(
                        0f,
                        10f,
                        0f,
                        10f,
                        10f,
                    ),
                    true,
                )
            for (t in 0 until world.tiles) if (world.water[t].toInt() == 0 && rng.chance(0.1f)) s.plants[t * 24] = 60
        }
    }
}
