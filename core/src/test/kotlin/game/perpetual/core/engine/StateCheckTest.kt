package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private class Lines : Log {
    val warnings = ArrayList<String>()

    override fun error(message: String, cause: Throwable?) = Unit

    override fun warn(message: String) {
        warnings += message
    }

    override fun info(message: String) = Unit

    override fun debug(message: String) = Unit
}

private fun simulation(state: SimState, strict: Boolean, log: Log? = null, vararg systems: SimSystem) =
    Simulation(state, systems.toList(), emptyList(), FakeSigns(), FakeResources(), log = log, strict = strict)

/** A state in which one value of each kind of thing is wrong. */
private fun broken(): SimState = makeState {
    makeHuman { slot ->
        health[slot] = Float.NaN
        needs[slot * 5 + 1] = 250f
        traits[slot * 8] = -1f
        maxAgeYears[slot] = 500f
        tile[slot] = 9_999
    }
    with(animals) {
        val slot = add(nextId++)
        energy[slot] = -3f
        health[slot] = 101f
        tile[slot] = -1
    }
    world.moisture[3] = 130.toByte()
    world.fireDays[4] = 11
    world.material[5] = 9
    world.water[6] = 77
    world.siteType[7] = 40
    plants[8] = 200.toByte()
    world.air = Air(oxygen = Float.NaN, carbonDioxide = 12f, poison = -1f, warmth = 6f, rain = Float.POSITIVE_INFINITY)
    world.materials[0].fertility = 20f
    world.materials[0].deposits[Deposit.TIN.ordinal] = -2f
    settlements += Settlement(
        id = nextId++,
        name = "Oru",
        home = 0,
        language = 0,
        parentLanguage = -1,
        splitTick = 0,
        foundedTick = 0,
        stock = FloatArray(Good.entries.size).also { it[Good.FOOD.ordinal] = -5f },
        hearthLit = false,
        toolLevel = 0f,
        order = 101f,
    )
}

class StateCheckTest {
    @Test
    fun `a strict run stops on a bad value and leaves it`() {
        val state = makeState { makeHuman { slot -> health[slot] = Float.NaN } }

        val stop = assertThrows(IllegalStateException::class.java) { simulation(state, strict = true).step() }

        assertTrue("health" in stop.message.orEmpty(), stop.message)
        assertTrue(state.humans.health[0].isNaN())
        assertEquals(0, state.tick)
    }

    @Test
    fun `the state is checked every 30 ticks, after the systems`() {
        val state = makeState { makeHuman() }
        val spoil = object : SimSystem {
            override val name = "spoil"

            override fun update(state: SimState, ctx: SimContext) {
                if (state.tick == 2) state.humans.wound[0] = 101f
            }
        }
        val sim = simulation(state, strict = true, systems = arrayOf(spoil))

        repeat(30) { sim.step() }

        val stop = assertThrows(IllegalStateException::class.java) { sim.step() }
        assertTrue("wound" in stop.message.orEmpty(), stop.message)
        assertEquals(30, state.tick)
    }

    @Test
    fun `otherwise the value is brought into range and logged, and the run goes on`() {
        val state = broken()
        val log = Lines()

        simulation(state, strict = false, log = log).step()

        val h = state.humans
        assertEquals(100f, h.health[0])
        assertEquals(100f, h.needs[1])
        assertEquals(0f, h.traits[0])
        assertEquals(132f, h.maxAgeYears[0])
        assertEquals(state.world.tiles - 1, h.tile[0])
        assertEquals(0f, state.animals.energy[0])
        assertEquals(100f, state.animals.health[0])
        assertEquals(0, state.animals.tile[0])
        assertEquals(100, state.world.moisture[3].toInt())
        assertEquals(10, state.world.fireDays[4].toInt())
        assertEquals(0, state.world.material[5].toInt())
        assertEquals(0, state.world.water[6].toInt())
        assertEquals(0, state.world.siteType[7].toInt())
        assertEquals(100, state.plants[8].toInt())
        assertEquals(Air(oxygen = 7f, carbonDioxide = 10f, poison = 0f, warmth = 6f, rain = 10f), state.world.air)
        assertEquals(10f, state.world.materials[0].fertility)
        assertEquals(0f, state.world.materials[0].deposits[Deposit.TIN.ordinal])
        assertEquals(0f, state.settlements[0].stock[Good.FOOD.ordinal])
        assertEquals(100f, state.settlements[0].order)
        assertEquals(1, state.tick)
        val all = log.warnings.joinToString()
        for (name in listOf("health", "needs", "energy", "moisture", "air", "fertility", "stock")) {
            assertTrue(name in all, "$name is not in: $all")
        }

        // Nothing is left to correct
        simulation(state.also { it.tick = 30 }, strict = true).step()
    }

    @Test
    fun `a state with ordinary values passes and is not changed`() {
        val state = makeFullState()
        state.events.clear()
        // The hash of the state as the tick should leave it: one day later
        state.tick = 77_761
        val expected = stateHash(state)
        state.tick = 77_760

        val log = Lines()
        simulation(state, strict = false, log = log).step()

        assertEquals(emptyList<String>(), log.warnings)
        // The one change of an empty tick is the list of years, which now reaches the current one
        state.years.subList(3, state.years.size).clear()
        assertEquals(expected, stateHash(state))
    }
}
