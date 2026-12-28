package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

private const val LOAM = 0xFF7A5C3A.toInt()
private const val GREEN = 0xFF20C040.toInt()
private const val RED = 0xFFC02020.toInt()

/** These need no world rule. NORMAL, POISON and WARMTH use `effectiveWarmth` and `poisonAt`, which are A3's. */
private val OWN_MODES = listOf(MapMode.FERTILITY, MapMode.MOISTURE, MapMode.SETTLEMENTS, MapMode.KNOWLEDGE, MapMode.DEPOSIT)

private fun simulation(state: SimState) = Simulation(state, emptyList(), emptyList(), FakeSigns(), FakeResources(), strict = true)

private fun SimState.picture(mode: MapMode, deposit: Deposit? = null): Snapshot =
    Snapshot(world.side).also { simulation(this).fill(it, mode, deposit) }

private fun SimState.colourAt(tile: Int, mode: MapMode = MapMode.NORMAL, deposit: Deposit? = null): Int =
    picture(mode, deposit).tileColour[tile]

private fun brightness(colour: Int): Int = 3 * (colour ushr 16 and 0xFF) + 6 * (colour ushr 8 and 0xFF) + (colour and 0xFF)

/** Each channel may be off by 1 from rounding. */
private fun assertColour(expected: Int, actual: Int) {
    for (shift in listOf(24, 16, 8, 0)) {
        val difference = abs((expected ushr shift and 0xFF) - (actual ushr shift and 0xFF))
        assertTrue(difference <= 1, "expected %08X, got %08X".format(expected, actual))
    }
}

/** Every tile is above freezing, whatever the season and the latitude add. */
private fun warm(patch: SimState.() -> Unit = {}) = makeState {
    world.air = Air(7f, 4f, 0f, 10f, 5f)
    patch()
}

private fun SimState.plant(id: Int, colour: Int) {
    plantSpecies += PlantSpecies(id, "Plant $id", colour, 0.2f, 0f, 0f, 8f, 0f, Habitat.LAND, FloatArray(5))
}

private fun SimState.settlement(id: Int, home: Int) {
    settlements += Settlement(id, "S$id", home, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f)
}

class SnapshotTest {
    @Test
    fun `the snapshot must be of the world's size`() {
        assertThrows(IllegalArgumentException::class.java) { simulation(makeState()).fill(Snapshot(32), MapMode.MOISTURE) }
    }

    @Test
    fun `it has the tick and the sites, floods and fires`() {
        val state = makeState {
            tick = 17
            world.siteType[1] = SiteType.FIELD.ordinal.toByte()
            world.floodDays[2] = 3
            world.fireDays[3] = 1
            world.siteType[4] = SiteType.HOSPITAL.ordinal.toByte()
            world.floodDays[4] = 1
            world.fireDays[4] = 1
        }

        val picture = state.picture(MapMode.MOISTURE)

        assertEquals(17, picture.tick)
        assertArrayEquals(byteArrayOf(0, 6, 0x20, 0x40, (16 or 0x20 or 0x40).toByte()), picture.overlay.copyOf(5))
    }

    @Test
    fun `it has the animals`() {
        val state = makeState {
            with(animals) {
                for (i in 0 until 3) {
                    val slot = add(50 + i)
                    tile[slot] = 10 + i
                    species[slot] = i.toByte()
                }
            }
        }

        val picture = state.picture(MapMode.MOISTURE)

        assertEquals(3, picture.animalCount)
        assertArrayEquals(intArrayOf(50, 51, 52), picture.animalId.copyOf(3))
        assertArrayEquals(intArrayOf(10, 11, 12), picture.animalTile.copyOf(3))
        assertArrayEquals(byteArrayOf(0, 1, 2), picture.animalSpecies.copyOf(3))
    }

    @Test
    fun `it has the people with a flag for perpetual, sick, child and followed`() {
        val state = makeState { tick = 12 * 365 }
        val plain = state.makeHuman()
        val perpetual = state.makeHuman { soul[it] = 900 }
        val sick = state.makeHuman { infection[it] = 0 }
        val child = state.makeHuman { bornTick[it] = 1 }
        val twelve = state.makeHuman { bornTick[it] = 0 }
        val followed = state.makeHuman { tile[it] = 3 }
        val all = state.makeHuman { slot ->
            soul[slot] = 901
            infection[slot] = 7
            bornTick[slot] = 12 * 365
        }
        state.pins += listOf(followed, all, 12_345)

        val picture = state.picture(MapMode.MOISTURE)

        assertEquals(7, picture.humanCount)
        assertArrayEquals(intArrayOf(plain, perpetual, sick, child, twelve, followed, all), picture.humanId.copyOf(7))
        assertArrayEquals(byteArrayOf(0, 1, 2, 4, 0, 8, 15), picture.humanFlags.copyOf(7))
        assertEquals(3, picture.humanTile[5])
    }

    @Test
    fun `it counts what there is`() {
        val state = makeState()
        state.makeHuman()
        state.makeHuman { soul[it] = 900 }
        state.unborn = 3
        state.soulQueue += listOf(901, 902)
        state.animals.add(500)
        state.settlement(600, home = 0)
        state.nodeState[0] = 1
        state.nodeState[1] = 2
        state.nodeState[2] = 1

        val stats = state.picture(MapMode.MOISTURE).stats

        assertEquals(2, stats.people)
        assertEquals(3, stats.unborn)
        assertEquals(1, stats.perpetuals)
        assertEquals(2, stats.waitingSouls)
        assertEquals(1, stats.animals)
        assertEquals(1, stats.settlements)
        // A node that only souls or records still hold is not one that the people know
        assertEquals(2, stats.nodesKnown)
    }

    @Test
    fun `the news is the newest 20 chronicle entries, oldest first, in a list that is never edited`() {
        val state = makeState()
        repeat(25) { state.chronicle += SimEvent(it, EventKind.DISASTER, keep = true) }
        val sim = simulation(state)
        val picture = Snapshot(16)
        sim.fill(picture, MapMode.MOISTURE)
        val first = picture.news

        assertEquals((5 until 25).toList(), first.map { it.tick })

        state.chronicle += SimEvent(25, EventKind.WORLD_EMPTY, keep = true)
        sim.fill(picture, MapMode.MOISTURE)

        assertEquals((6..25).toList(), picture.news.map { it.tick })
        assertEquals((5 until 25).toList(), first.map { it.tick })
    }

    @Test
    fun `filling leaves the state and the random numbers as they were`() {
        assertUnchangedBy(OWN_MODES)
    }

    @Test
    fun `filling the maps that use the world rules leaves the state as it was`() {
        assertUnchangedBy(MapMode.entries)
    }

    private fun assertUnchangedBy(modes: List<MapMode>) {
        val state = warm {
            plant(0, GREEN)
            plants[0] = 50
            makeHuman()
            settlement(600, home = 0)
        }
        val sim = simulation(state)
        val before = stateHash(state)
        val random = sim.rngStates()
        val picture = Snapshot(16)

        for (mode in modes) {
            picture.tileColour.fill(0)
            sim.fill(picture, mode, Deposit.COAL)
            assertTrue(picture.tileColour.all { it ushr 24 == 0xFF }, "a tile of $mode is not opaque")
        }

        assertEquals(before, stateHash(state))
        for (stream in Stream.entries) assertArrayEquals(random.getValue(stream), sim.rngStates().getValue(stream), stream.name)
    }

    @Test
    fun `bare land has its material's colour`() {
        assertColour(LOAM, warm().colourAt(0))
    }

    @Test
    fun `land turns up to 70 per cent towards the colour of its strongest plant`() {
        val state = warm {
            plant(0, GREEN)
            plant(3, RED)
            plants[0 * 24 + 0] = 100
            plants[1 * 24 + 0] = 20
            plants[1 * 24 + 3] = 50
        }

        val picture = state.picture(MapMode.NORMAL)

        // Loam 7A5C3A, 70% of the way to 20C040
        assertColour(0xFF3BA23E.toInt(), picture.tileColour[0])
        // 35% of the way to the red, which is the stronger plant there
        assertColour(0xFF924731.toInt(), picture.tileColour[1])
    }

    @Test
    fun `water is coloured by its salt and poison, not by the land under it`() {
        val state = warm {
            world.materials += Material(1, "Red", RED, 2f, 0f, 2f, 0f, 0f, FloatArray(Deposit.entries.size))
            world.bodies += WaterBody(1, "Fresh", WaterKind.LAKE, 0f, 0f, 1f, 6f)
            world.bodies += WaterBody(2, "Salt", WaterKind.SEA, 8f, 0f, 1f, 6f)
            world.bodies += WaterBody(3, "Foul", WaterKind.LAKE, 0f, 8f, 1f, 6f)
            world.water[0] = 1
            world.water[1] = 2
            world.water[2] = 3
            world.water[3] = 1
            world.material[3] = 1
        }

        val picture = state.picture(MapMode.NORMAL)

        val (fresh, salt, foul, overRed) = picture.tileColour.copyOf(4).toList()
        assertEquals(fresh, overRed)
        assertNotEquals(fresh, salt)
        assertNotEquals(fresh, foul)
        assertNotEquals(salt, foul)
        assertNotEquals(LOAM, fresh)
    }

    @Test
    fun `freezing tiles are tinted with snow`() {
        // With warmth 0 nothing that the season or the latitude add can reach 4.3
        val cold = makeState { world.air = Air(7f, 4f, 0f, 0f, 5f) }

        assertTrue(brightness(cold.colourAt(0)) > brightness(warm().colourAt(0)))
    }

    @Test
    fun `the fertility map is brighter on richer and rested land`() {
        val state = makeState {
            world.materials += Material(1, "Poor", LOAM, 2f, 0f, 1f, 0f, 0f, FloatArray(Deposit.entries.size))
            world.material[1] = 1
            world.fatigue[2] = 100
        }

        val picture = state.picture(MapMode.FERTILITY)

        assertTrue(brightness(picture.tileColour[0]) > brightness(picture.tileColour[1]))
        assertTrue(brightness(picture.tileColour[0]) > brightness(picture.tileColour[2]))
    }

    @Test
    fun `the moisture map is brighter where it is wetter`() {
        val state = makeState {
            world.moisture[1] = 40
            world.moisture[2] = 100
        }

        val picture = state.picture(MapMode.MOISTURE)

        assertTrue(brightness(picture.tileColour[1]) > brightness(picture.tileColour[0]))
        assertTrue(brightness(picture.tileColour[2]) > brightness(picture.tileColour[1]))
    }

    @Test
    fun `the poison map is brighter where there is more poison`() {
        val state = makeState {
            world.taint[1] = 40
            world.taint[2] = 100
        }

        val picture = state.picture(MapMode.POISON)

        assertTrue(brightness(picture.tileColour[1]) > brightness(picture.tileColour[0]))
        assertTrue(brightness(picture.tileColour[2]) > brightness(picture.tileColour[1]))
    }

    @Test
    fun `the warmth map is brighter in a warmer world`() {
        val cold = makeState { world.air = Air(7f, 4f, 0f, 0f, 5f) }

        assertTrue(brightness(warm().colourAt(100, MapMode.WARMTH)) > brightness(cold.colourAt(100, MapMode.WARMTH)))
    }

    @Test
    fun `the settlement map colours homes and members by their settlement`() {
        val state = makeState {
            settlement(600, home = 4 * 16 + 4)
            settlement(601, home = 12 * 16 + 12)
        }
        state.makeHuman {
            settlement[it] = 600
            tile[it] = 15
        }

        val picture = state.picture(MapMode.SETTLEMENTS)

        val plain = picture.tileColour[255]
        val first = picture.tileColour[4 * 16 + 4]
        assertNotEquals(plain, first)
        assertNotEquals(plain, picture.tileColour[12 * 16 + 12])
        assertNotEquals(first, picture.tileColour[12 * 16 + 12])
        assertEquals(first, picture.tileColour[5 * 16 + 5])
        assertEquals(first, picture.tileColour[15])
    }

    @Test
    fun `the knowledge map is brighter where people know more`() {
        val state = makeState()
        state.makeHuman { tile[it] = 1 }
        state.makeHuman {
            tile[it] = 2
            known[it * 6] = 0b111
        }
        state.makeHuman { tile[it] = 2 }

        val picture = state.picture(MapMode.KNOWLEDGE)

        assertNotEquals(picture.tileColour[0], picture.tileColour[1])
        assertTrue(brightness(picture.tileColour[2]) > brightness(picture.tileColour[1]))

        // The next picture does not remember where they were
        state.humans.remove(1)
        state.humans.remove(1)
        assertEquals(picture.tileColour[0], state.picture(MapMode.KNOWLEDGE).tileColour[2])
    }

    @Test
    fun `the deposit map shows what is left of one deposit`() {
        val ore = FloatArray(Deposit.entries.size).also { it[Deposit.COPPER.ordinal] = 10f }
        val state = makeState {
            world.materials += Material(1, "Copper", LOAM, 2f, 0f, 7f, 0f, 0f, ore)
            world.material[1] = 1
            world.material[2] = 1
            world.mined[2] = 100
        }

        val copper = state.picture(MapMode.DEPOSIT, Deposit.COPPER)
        val tin = state.picture(MapMode.DEPOSIT, Deposit.TIN)

        assertTrue(brightness(copper.tileColour[1]) > brightness(copper.tileColour[0]))
        assertEquals(copper.tileColour[0], copper.tileColour[2])
        assertEquals(tin.tileColour[0], tin.tileColour[1])
    }
}
