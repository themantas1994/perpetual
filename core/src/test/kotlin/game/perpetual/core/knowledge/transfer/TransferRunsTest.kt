package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.lang.management.ManagementFactory

/** Whole worlds: the same after a load, and what teaching, skill, records and loss cost with 10,000 people. */
class TransferRunsTest {
    /**
     * [people] in [towns] settlements with a library each, who know a random part of the first [known] nodes of the tree, each with
     * the nodes before it, speak their town's language and do all kinds of work; [records] records, a third of them in libraries; souls that wait; warned towns, sour
     * water and fires.
     */
    private fun fullWorld(side: Int, people: Int, towns: Int, known: Int, records: Int): SimState {
        val s = makeState(side = side, tree = gameTree)
        val world = s.world
        val rng = createRng(3, Stream.NATURE)
        s.nextId = 100_000
        world.bodies += WaterBody(1, "Sour", WaterKind.LAKE, 0f, 0f, 3f, 0f)
        for (t in 0 until world.tiles step 97) world.water[t] = 1
        val homes = List(towns) {
            val town = s.town(rng.int(side), rng.int(side))
            town.language = s.language()
            world.water[town.home] = 0
            world.siteType[town.home] = SiteType.SCHOOL.ordinal.toByte()
            world.siteCondition[town.home] = 100
            if (it % 3 == 0) town.aid[Aid.WARNING.ordinal] = 1f
            town
        }
        val rules = NodeRules(s.tree)
        val inOrder = s.tree.nodes.sortedBy { it.era }
        repeat(people) {
            val town = homes[it % towns]
            val id = s.makeHuman { slot ->
                settlement[slot] = town.id
                home[slot] = town.home
                bornTick[slot] = -(6 + rng.int(60)) * 365
                action[slot] = s.tree.action("lecture").index.toShort()
                for (node in inOrder) {
                    if (node.index < known && rules.isNext(this, slot, node.index) && (node.index < 12 || rng.chance(0.8f))) {
                        val word = slot * KNOWN_LONGS + node.index / 64
                        this.known[word] = this.known[word] or (1L shl node.index)
                        skill[slot * s.tree.nodes.size + node.index] = (5 + rng.int(90)).toByte()
                    }
                }
            }
            s.minds.getValue(id).languages = intArrayOf(town.language)
        }
        val materials = RecordMaterial.entries
        repeat(records) {
            val town = homes[it % towns]
            val tile = if (it % 3 == 0) town.home else rng.int(world.tiles)
            val material = materials[rng.int(materials.size)]
            s.records += Record(s.nextId++, rng.int(s.tree.nodes.size), tile, town.language, material, -1, 0, 100f)
        }
        repeat(200) {
            val skills = ByteArray(s.tree.nodes.size)
            val held = LongArray(KNOWN_LONGS) { rng.nextLong() and rng.nextLong() and rng.nextLong() }
            held[KNOWN_LONGS - 1] = 0
            s.souls += Soul(
                s.nextId++, "Ona", 0, ArrayList(), ArrayList(), ArrayList(), IntArray(0), held, skills, 0, ByteArray(18),
                ByteArray(18), ShortArray(10), ShortArray(Instinct.entries.size + s.tree.actions.size),
            )
        }
        move(s, createRng(4, Stream.BEHAVIOUR))
        return s
    }

    /** A day of walking around home and of work. */
    private fun move(s: SimState, rng: game.perpetual.core.contracts.Rng) {
        val h = s.humans
        val side = s.world.side
        for (slot in 0 until h.count) {
            val home = h.home[slot]
            val x = (home % side + rng.int(9) - 4).coerceIn(0, side - 1)
            val y = (home / side + rng.int(9) - 4).coerceIn(0, side - 1)
            h.tile[slot] = y * side + x
            h.doing[slot] = rng.int(Instinct.entries.size + s.tree.actions.size).toShort()
        }
        for (i in 0 until 50) s.world.fireDays[rng.int(s.world.tiles)] = rng.int(3).toByte()
    }

    @Test
    fun `a world that is saved and loaded goes on the same`() {
        fun simulate(state: SimState, rng: Map<Stream, LongArray>? = null) = Simulation(
            state,
            listOf(DiscoverySystem(Answers(need = 40f)), TransferSystem(Answers())),
            emptyList(),
            PhenomenonSigns(state),
            DistanceResourceIndex(),
            rng,
            strict = true,
        )

        fun world() = fullWorld(side = 64, people = 400, towns = 8, known = 60, records = 300)
        val straight = world()
        simulate(straight).let { run -> repeat(200) { run.step() } }

        val before = world()
        val run = simulate(before)
        repeat(97) { run.step() }
        val saved = ByteArrayOutputStream()
        SaveCodec.write(before, run.rngStates(), SaveMeta(0, "test"), saved)
        val loaded = SaveCodec.read(ByteArrayInputStream(saved.toByteArray()), gameTree) as LoadResult.Loaded
        val rest = simulate(loaded.state, loaded.rng)
        repeat(103) { rest.step() }
        assertEquals(stateHash(straight), stateHash(loaded.state))
    }

    /**
     * Prints what it measured. The share of the tick (9.8) is judged from the print and on a phone (C2): this machine is shared and
     * is not a phone. New events, memories and bonds are saved data and do not count towards the bytes.
     */
    @Test
    fun `a day of 10,000 people and 4,000 records, measured here, not on a phone`() = measureSystem(towns = 170)

    @Test
    fun `a day of 10,000 people around one library, measured here, not on a phone`() = measureSystem(towns = 1)

    private fun measureSystem(towns: Int) {
        val s = fullWorld(side = 256, people = 10_000, towns = towns, known = 200, records = 4_000)
        val ctx = RealContext(s)
        val system = TransferSystem(Answers())
        val rng = createRng(9, Stream.BEHAVIOUR)
        val result = measure(s) { day ->
            move(s, rng)
            s.tick = 1000 + day
            // Records that fire has taken are written again, so that there are always as many
            while (s.records.size < 4_000) {
                val town = s.settlements[rng.int(towns)]
                val node = rng.int(s.tree.nodes.size)
                s.records += Record(s.nextId++, node, town.home, town.language, RecordMaterial.CLAY, -1, s.tick, 100f)
            }
            ({ system.update(s, ctx) })
        }
        println("TransferSystem, 10,000 people, 4,000 records, $towns settlement(s), side 256, JVM here, not a phone: $result")
        assertTrue(result.bytesWithoutEvents <= MOST_BYTES) { "$result" }
        // A loose guard against a change of order of magnitude: this machine is shared
        assertTrue(result.mean <= 60.0) { "$result" }
    }

    @Test
    fun `a day of 10,000 lessons and practice, measured here, not on a phone`() {
        val s = fullWorld(side = 256, people = 10_000, towns = 170, known = 200, records = 0)
        println("the first of them knows ${(0 until s.tree.nodes.size).count { knowsNode(s.humans, 0, it) }} nodes")
        val ctx = RealContext(s)
        val parts = Answers()
        val rng = createRng(9, Stream.BEHAVIOUR)
        val h = s.humans
        val result = measure(s) { day ->
            s.tick = 1000 + day
            move(s, rng)
            (
                {
                    for (learner in 0 until h.count) {
                        // A townsmate, as a teacher of the next slot of the same town
                        val teacher = (learner + 170) % h.count
                        val node = nextLesson(s, teacher, learner, ctx, parts)
                        if (node >= 0) teach(s, teacher, learner, node, ctx, parts)
                        practise(s, teacher, node, 1f)
                    }
                }
                )
        }
        println("10,000 nextLesson, teach and practise calls, JVM here, not a phone: $result")
        assertTrue(result.bytesWithoutEvents <= MOST_BYTES) { "$result" }
        assertTrue(result.mean <= 150.0) { "$result" }
    }

    private class Measured(val mean: Double, val worst: Double, val bytes: Long, val events: Double, val bytesWithoutEvents: Long) {
        override fun toString() = "CPU time a tick: mean %.3f ms, worst 8 in a row %.3f; %d bytes a tick with %.1f events, %d without them"
            .format(mean, worst, bytes, events, bytesWithoutEvents)
    }

    /** [prepare] sets a day up and returns what is measured on it. */
    private fun measure(s: SimState, prepare: (day: Int) -> () -> Unit): Measured {
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val times = LongArray(DAYS)
        var bytes = 0L
        var events = 0L
        for (day in 0 until WARM_UP + DAYS) {
            val work = prepare(day)
            val start = bean.currentThreadCpuTime
            val allocated = bean.currentThreadAllocatedBytes
            work()
            val used = bean.currentThreadAllocatedBytes - allocated
            val time = bean.currentThreadCpuTime - start
            if (day >= WARM_UP) {
                times[day - WARM_UP] = time
                bytes += used
                events += s.events.size
            }
            s.events.clear()
        }
        val worst = times.toList().windowed(8) { it.average() }.max() / 1e6
        // An event is 48 bytes on this JVM, and the list that holds it grows now and then
        return Measured(times.average() / 1e6, worst, bytes / DAYS, events / DAYS.toDouble(), (bytes - events * 64) / DAYS)
    }

    private companion object {
        const val WARM_UP = 90
        const val DAYS = 120

        /** A tenth of the 200 KB that all systems together may allocate (9.8). */
        const val MOST_BYTES = 20_000L
    }
}
