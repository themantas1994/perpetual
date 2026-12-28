package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.TileHold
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

private fun memory(feeling: Int = 0, weight: Float = 50f) =
    Memory(0, EventKind.BIRTH, -1, 0, null, feeling.toByte(), weight, otherName = "Aru")

/** A person with one [memory] and one bond of this [strength]. */
private fun SimState.person(memory: Memory = memory(), strength: Float = 0f): Int = makeHuman().also { id ->
    minds.getValue(id).memories += memory
    minds.getValue(id).bonds += Bond(99, BondKind.FRIEND, strength)
}

private fun SimState.soul(memory: Memory = memory(), strength: Float = 0f, skilled: Int = 0, seen: Int = 0) {
    souls += Soul(
        id = 900,
        firstName = "Ona",
        waitingSince = 0,
        pastLives = ArrayList(),
        memories = arrayListOf(memory),
        bonds = arrayListOf(Bond(99, BondKind.CHILD, strength)),
        languages = IntArray(0),
        known = LongArray(6),
        skill = byteArrayOf(skilled.toByte()),
        phenomena = 0,
        bestSeen = byteArrayOf(seen.toByte()),
        bestHandled = byteArrayOf(seen.toByte()),
        experience = ShortArray(10),
        did = ShortArray(11),
    )
}

private fun plant(tolerance: FloatArray = FloatArray(5)) = PlantSpecies(0, "Reed", 0, 0.2f, 2f, 8f, 1f, 0f, Habitat.SHORE, tolerance)

private fun animal(tolerance: FloatArray = FloatArray(5)) = AnimalSpecies(
    0, "Deer", 0, IntArray(0), IntArray(0), size = 5f, temper = 5f, speed = 6, litter = 1, gestationDays = 200,
    matureDays = 500, lifespanDays = 5_000, habitat = Habitat.LAND, flies = false, capShare = 0.12f, tolerance = tolerance,
)

private fun strain(spread: Float = 0.2f, lethality: Float = 0.05f, days: Int = 12, immunityDays: Int = 3_650) =
    Strain(0, "Grey cough", Route.CONTACT, spread, lethality, days, immunityDays, bornTick = 0)

class StateCheckTest {
    private fun assertStops(name: String, patch: SimState.() -> Unit) {
        val state = makeState(patch = patch)
        val before = stateHash(state)

        val stop = assertThrows(IllegalStateException::class.java, { simulation(state, strict = true).step() }, name)

        assertTrue(name in stop.message.orEmpty(), "$name is not in: ${stop.message}")
        assertEquals(before, stateHash(state), "$name was changed")
    }

    @Test
    fun `a strict run stops on a bad bond or memory, of a person or a soul`() {
        assertStops("bond strength") { person(strength = -101f) }
        assertStops("bond strength") { person(strength = Float.NaN) }
        assertStops("memory weight") { person(memory(weight = Float.NaN)) }
        assertStops("memory weight") { person(memory(weight = 101f)) }
        assertStops("memory feeling") { person(memory(feeling = 101)) }
        assertStops("soul bond strength") { soul(strength = 101f) }
        assertStops("soul memory weight") { soul(memory(weight = -1f)) }
        assertStops("soul memory feeling") { soul(memory(feeling = -101)) }
        assertStops("soul skill") { soul(skilled = 101) }
        assertStops("soul bestSeen") { soul(seen = 101) }
    }

    @Test
    fun `a strict run stops on a bad species value`() {
        assertStops("growth") { plantSpecies += plant().apply { growth = Float.NaN } }
        assertStops("woody") { plantSpecies += plant().apply { woody = 11f } }
        assertStops("fibre") { plantSpecies += plant().apply { fibre = -1f } }
        assertStops("edible") { plantSpecies += plant().apply { edible = Float.NaN } }
        assertStops("sap") { plantSpecies += plant().apply { sap = 11f } }
        assertStops("plant tolerance") { plantSpecies += plant(floatArrayOf(0f, 0f, 11f, 0f, 0f)) }
        assertStops("size") { animalSpecies += animal().apply { size = Float.NaN } }
        assertStops("species temper") { animalSpecies += animal().apply { temper = 11f } }
        assertStops("species tolerance") { animalSpecies += animal(floatArrayOf(-1f, 0f, 0f, 0f, 0f)) }
    }

    @Test
    fun `a strict run stops on a strain or a held tile out of range`() {
        assertStops("spread") { strains[0] = strain(spread = 0.5f) }
        assertStops("lethality") { strains[0] = strain(lethality = Float.NaN) }
        assertStops("strain days") { strains[0] = strain(days = 4) }
        assertStops("immunity") { strains[0] = strain(immunityDays = 36_501) }
        assertStops("held moisture") { world.holds += TileHold(0, 101, null, null) }
        assertStops("held taint") { world.holds += TileHold(0, null, null, -1) }
    }

    @Test
    fun `bonds and memories are brought into range`() {
        val state = makeState {
            person(memory(feeling = 120, weight = Float.NaN), strength = -150f)
            person(memory(feeling = -128, weight = 101f), strength = Float.NaN)
            soul(memory(feeling = -101, weight = -1f), strength = 101f, skilled = 200, seen = 101)
        }
        val log = Lines()

        simulation(state, strict = false, log = log).step()

        val (first, second) = state.minds.keys.sorted().map { state.minds.getValue(it) }
        assertEquals(100, first.memories[0].feeling.toInt())
        assertEquals(0f, first.memories[0].weight)
        assertEquals("Aru", first.memories[0].otherName)
        assertEquals(-100f, first.bonds[0].strength)
        assertEquals(-100, second.memories[0].feeling.toInt())
        assertEquals(100f, second.memories[0].weight)
        assertEquals(0f, second.bonds[0].strength)
        val soul = state.souls[0]
        assertEquals(-100, soul.memories[0].feeling.toInt())
        assertEquals(0f, soul.memories[0].weight)
        assertEquals(100f, soul.bonds[0].strength)
        assertEquals(100, soul.skill[0].toInt())
        assertEquals(100, soul.bestSeen[0].toInt())
        assertEquals(100, soul.bestHandled[0].toInt())
        val all = log.warnings.joinToString()
        for (name in listOf("bond strength", "memory weight", "memory feeling", "soul skill")) assertTrue(name in all, all)

        state.tick = 30
        simulation(state, strict = true).step()
    }

    @Test
    fun `species, strains and held tiles are brought into range`() {
        val state = makeState {
            plantSpecies += plant(floatArrayOf(Float.NaN, 11f, 3f, 3f, 3f)).apply {
                growth = Float.NaN
                woody = 11f
                fibre = -1f
                edible = 20f
                sap = Float.POSITIVE_INFINITY
            }
            animalSpecies += animal(floatArrayOf(-1f, Float.NaN, 3f, 3f, 3f)).apply {
                size = 12f
                temper = Float.NaN
            }
            strains[0] = strain(spread = 0.5f, lethality = Float.NaN, days = 100, immunityDays = 1)
            world.holds += TileHold(0, 101, null, -1)
        }

        simulation(state, strict = false).step()

        val reed = state.plantSpecies[0]
        assertEquals(listOf(0f, 10f, 0f, 10f, 10f), listOf(reed.growth, reed.woody, reed.fibre, reed.edible, reed.sap))
        assertEquals(listOf(3.5f, 10f, 3f, 3f, 3f), reed.tolerance.toList())
        val deer = state.animalSpecies[0]
        assertEquals(listOf(10f, 0f), listOf(deer.size, deer.temper))
        assertEquals(listOf(0f, 8.5f, 3f, 3f, 3f), deer.tolerance.toList())
        val cough = checkNotNull(state.strains[0])
        assertEquals(0.4f, cough.spread)
        assertEquals(0.001f, cough.lethality)
        assertEquals(60, cough.days)
        assertEquals(365, cough.immunityDays)
        assertEquals("Grey cough", cough.name)
        val hold = state.world.holds[0]
        assertEquals(100, hold.moisture)
        assertEquals(null, hold.fatigue)
        assertEquals(0, hold.taint)

        state.tick = 30
        simulation(state, strict = true).step()
    }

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
