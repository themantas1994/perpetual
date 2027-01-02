package game.perpetual.core.integration

import game.perpetual.core.behaviour.crowd
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tol
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.createRng
import game.perpetual.core.engine.gameSystems
import game.perpetual.core.knowledge.PhenomenonSigns
import game.perpetual.core.nature.addDefaultSpecies
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.management.ManagementFactory

/**
 * A whole tick at the full scale of spec 12.5: side 256, 10,000 people who know 100 nodes each, 20,000 animals, by system. It prints the
 * time and the bytes, which C2 brings under the budgets of spec 9.8 on the phone; here only a fault of another order fails.
 */
class WholeTickTest {
    private val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    /** Runs [inner] and adds up the processor time and the bytes of the days that are measured. */
    private inner class Timed(private val inner: SimSystem) : SimSystem {
        override val name = inner.name
        var nanos = 0L
        var bytes = 0L

        override fun update(state: SimState, ctx: SimContext) {
            val from = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            inner.update(state, ctx)
            nanos += bean.currentThreadCpuTime - start
            bytes += bean.currentThreadAllocatedBytes - from
        }
    }

    /** The species of the game, as many animals as a world may hold, and grass besides the grain of the speed gate. */
    private fun stock(s: SimState) {
        s.plantSpecies.clear()
        s.animalSpecies.clear()
        addDefaultSpecies(s)
        for (t in 0 until s.world.tiles) s.plants[t * Limits.MAX_PLANT_SPECIES + 1] = s.plants[t * Limits.MAX_PLANT_SPECIES]
        val rng = createRng(1, Stream.NATURE)
        val land = (0 until s.world.tiles).filter { s.world.water[it].toInt() == 0 }
        s.animals.count = 0
        repeat(Limits.MAX_ANIMALS) {
            val slot = s.animals.add(s.nextId++)
            // Two hunters for 30 grazers, and no fish, whose water this is not
            val species = if (it % 16 == 0) HUNTER else it % GRAZERS
            s.animals.species[slot] = species.toByte()
            s.animals.tile[slot] = land[rng.int(land.size)]
            s.animals.female[slot] = it % 2 == 0
            s.animals.bornTick[slot] = -rng.int(3_000)
            s.animals.temper[slot] = s.animalSpecies[species].temper
            s.animalSpecies[species].tolerance.copyInto(s.animals.tolerance, slot * Tol.entries.size)
        }
        s.animals.energy.fill(100f, 0, s.animals.count)
        s.animals.health.fill(100f, 0, s.animals.count)
    }

    private fun measure(towns: Int) {
        val s = crowd(towns, nodeCount = 100).also(::stock)
        val systems = gameSystems().map { Timed(it) }
        val simulation = Simulation(s, systems, emptyList(), PhenomenonSigns(s), DistanceResourceIndex())
        var nanos = 0L
        var bytes = 0L
        var worst = 0L
        repeat(WARM + MEASURED) { day ->
            if (day == WARM) {
                systems.forEach {
                    it.nanos = 0
                    it.bytes = 0
                }
            }
            val from = bean.currentThreadAllocatedBytes
            val start = bean.currentThreadCpuTime
            simulation.step()
            val taken = bean.currentThreadCpuTime - start
            if (day >= WARM) {
                nanos += taken
                worst = maxOf(worst, taken)
                bytes += bean.currentThreadAllocatedBytes - from
            }
            // So many could not live off this land. Who is there has enough, so that the crowd stays one
            s.animals.energy.fill(100f, 0, s.animals.count)
            s.animals.health.fill(100f, 0, s.animals.count)
            for (town in s.settlements) town.stock[Good.FOOD.ordinal] = maxOf(town.stock[Good.FOOD.ordinal], 60_000f / s.settlements.size)
        }
        println("$towns settlements, ${s.humans.count} people and ${s.animals.count} animals left after ${WARM + MEASURED} days:")
        println("  whole tick  mean %.1f ms, worst %.1f ms, %,d bytes".format(nanos / 1e6 / MEASURED, worst / 1e6, bytes / MEASURED))
        for (it in systems) println("  %-12s mean %5.1f ms, %,9d bytes".format(it.name, it.nanos / 1e6 / MEASURED, it.bytes / MEASURED))
        assertTrue(s.humans.count + s.unborn <= Limits.MAX_HUMANS)
        assertTrue(nanos / 1e6 / MEASURED < MOST_MS, "a tick of ${nanos / 1e6 / MEASURED} ms")
    }

    @Test
    fun `a whole day of 10,000 people and 20,000 animals, by system`() {
        measure(towns = 170)
        measure(towns = 5)
    }

    private companion object {
        const val WARM = 40
        const val MEASURED = 40
        const val MOST_MS = 400.0
        const val GRAZERS = 6
        const val HUNTER = 8
    }
}
