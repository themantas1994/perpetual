package game.perpetual.core.knowledge

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.lang.management.ManagementFactory

/** Whole worlds: the same after a load, and what a tick costs with 10,000 people. */
class DiscoveryRunsTest {
    /**
     * A generated world with plants on a third of the land, animals, and people in [towns] settlements with hearths and stores, who
     * know the first [known] nodes of the tree and do all kinds of work.
     */
    private fun fullWorld(side: Int, people: Int, animals: Int, towns: Int, known: Int): SimState {
        val s = generateWorld(WorldSpec(3, side, 0.35f, 2f, 2f, defaultAir, 0, 0), gameTree)
        val world = s.world
        val rng = createRng(3, Stream.NATURE)
        for (i in 0 until 13) {
            s.plantSpecies += PlantSpecies(
                i, "Plant $i", 0, 0.1f,
                if (i % 3 ==
                    0
                ) {
                    9f
                } else {
                    0f
                },
                2f, if (i % 3 == 1) 8f else 1f, if (i == 5) 8f else 0f, Habitat.LAND, FloatArray(5),
            )
        }
        for (t in 0 until world.tiles) {
            world.moisture[t] = rng.int(80).toByte()
            if (world.water[t].toInt() == 0) for (k in 0 until 4) s.plants[t * 24 + rng.int(13)] = rng.int(60).toByte()
        }
        for (i in 0 until 6) {
            val habitat = if (i == 5) Habitat.WATER else Habitat.LAND
            s.animalSpecies += AnimalSpecies(
                i, "Animal $i", 0, IntArray(0), IntArray(0), 3f, 3f, 3, 1, 30, 100, 1000, habitat, i == 4, 0.1f, FloatArray(5),
            )
        }
        val land = (0 until world.tiles).filter { world.water[it].toInt() == 0 }
        val water = (0 until world.tiles).filter { world.water[it].toInt() != 0 }
        s.nextId = 100_000
        val homes = List(towns) { s.addSettlement(land[rng.int(land.size)]) }
        for ((i, town) in homes.withIndex()) {
            town.hearthLit = true
            for (good in Good.entries) if ((good.ordinal + i) % 3 == 0) town.stock[good.ordinal] = 500f
            if (i % 5 == 0) town.epidemicSince = 0
            world.siteType[town.home] = SiteType.HUT.ordinal.toByte()
            world.siteCondition[town.home] = 100
        }
        repeat(animals) {
            val slot = s.animals.add(s.nextId++)
            s.animals.species[slot] = rng.int(6).toByte()
            s.animals.tile[slot] = if (s.animals.species[slot].toInt() == 5) water[rng.int(water.size)] else land[rng.int(land.size)]
            s.animals.health[slot] = 100f
            if (it % 4 == 0) s.animals.owner[slot] = homes[it % towns].id
        }
        repeat(people) {
            s.makeHuman { slot ->
                val town = homes[it % towns]
                settlement[slot] = town.id
                home[slot] = town.home
                bornTick[slot] = -rng.int(60 * 365)
                studyDays[slot] = rng.float() * 100
                for (node in 0 until known) this.known[slot * 6 + node / 64] = this.known[slot * 6 + node / 64] or (1L shl node)
                if (it % 20 == 0) infection[slot] = 1
            }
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
            if (s.world.water[y * side + x].toInt() == 0) h.tile[slot] = y * side + x
            h.doing[slot] = rng.int(Instinct.entries.size + s.tree.actions.size).toShort()
            h.health[slot] = 100f
        }
    }

    @Test
    fun `a world that is saved and loaded finds out the same`() {
        fun simulate(state: SimState, rng: Map<Stream, LongArray>? = null) = Simulation(
            state,
            listOf(EnvironmentSystem { _, _ -> 5 }, DiscoverySystem(Answers(need = 40f))),
            emptyList(),
            PhenomenonSigns(state),
            DistanceResourceIndex(),
            rng,
            strict = true,
        )

        fun world() = fullWorld(side = 128, people = 400, animals = 500, towns = 8, known = 20)
        val straight = world()
        simulate(straight).let { run -> repeat(200) { run.step() } }

        val before = world()
        val run = simulate(before)
        // Not at the turn of a window, nor at a rebuild
        repeat(97) { run.step() }
        val saved = ByteArrayOutputStream()
        SaveCodec.write(before, run.rngStates(), SaveMeta(0, "test"), saved)
        val loaded = SaveCodec.read(ByteArrayInputStream(saved.toByteArray()), gameTree) as LoadResult.Loaded
        val rest = simulate(loaded.state, loaded.rng)
        repeat(103) { rest.step() }
        assertEquals(stateHash(straight), stateHash(loaded.state))
        assertTrue(straight.firstKnown.any { it >= 0 }, "something was found out")
    }

    /**
     * Prints what it measured. The share of the tick (9.8) is judged from the print and on a phone (C2): this machine is shared and is
     * not a phone. New memories and events are saved data and do not count towards the bytes.
     */
    @Test
    fun `10,000 people in 170 settlements, measured here, not on a phone`() = measure(towns = 170)

    @Test
    fun `10,000 people in one settlement, measured here, not on a phone`() = measure(towns = 1)

    @Test
    fun `10,000 people in two settlements side by side, measured here, not on a phone`() = measure(towns = 2, together = true)

    private fun measure(towns: Int, together: Boolean = false) {
        val s = fullWorld(side = 256, people = 10_000, animals = 20_000, towns = towns, known = 100)
        if (together) {
            for (town in s.settlements) town.home = s.settlements[0].home
            for (slot in 0 until s.humans.count) s.humans.home[slot] = s.settlements[0].home
        }
        val ctx = RealContext(s)
        val system = DiscoverySystem(Answers(need = 40f))
        val rng = createRng(9, Stream.BEHAVIOUR)
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val warmUp = 120
        val times = LongArray(120)
        val looks = LongArray(120)
        var bytes = 0L
        var events = 0L
        for (day in 0 until warmUp + times.size) {
            s.tick = 1000 + day
            if (s.tick % 30 == 0) ctx.signs.roll(s.tick)
            s.world.windy = day % 7 == 0
            for (i in 0 until 50) s.world.fireDays[rng.int(s.world.tiles)] = (day % 2).toByte()
            move(s, rng)
            val look = bean.currentThreadCpuTime
            for (slot in 0 until s.humans.count) lookAround(s, slot)
            val start = bean.currentThreadCpuTime
            val allocated = bean.currentThreadAllocatedBytes
            system.update(s, ctx)
            val used = bean.currentThreadAllocatedBytes - allocated
            val time = bean.currentThreadCpuTime - start
            if (day >= warmUp) {
                times[day - warmUp] = time
                looks[day - warmUp] = start - look
                bytes += used
                events += s.events.size
            }
            s.events.clear()
        }
        // The worst mean over 8 ticks in a row (9.8)
        val worst = times.toList().windowed(8) { it.average() }.max() / 1e6
        val perDay = bytes / times.size
        times.sort()
        println(
            "DiscoverySystem, 10,000 people, %d settlement(s), 20,000 animals, side 256, JVM on this machine, not a phone: CPU time a tick: "
                .format(towns) +
                "mean %.3f ms, median %.3f, worst 8 in a row %.3f, max %.3f; %d bytes a tick with %.1f events; 10,000 lookAround %.3f ms"
                    .format(
                        times.average() / 1e6,
                        times[times.size / 2] / 1e6,
                        worst,
                        times.last() / 1e6,
                        perDay,
                        events / times.size.toDouble(),
                        looks.average() / 1e6,
                    ),
        )
        // An event is 48 bytes on this JVM
        assertTrue(bytes - events * 64L <= times.size * 1_000L, "$perDay bytes a tick with ${events / times.size} events")
        // A loose guard against a change of order of magnitude
        assertTrue(times.average() / 1e6 <= 15.0)
    }
}
