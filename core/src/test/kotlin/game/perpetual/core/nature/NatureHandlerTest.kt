package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tol
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.biomass
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NatureHandlerTest {
    private val s = natureState(32) { lakeRow(8) }
    private val ctx = makeContext(state = s)
    private val handler = NatureHandler()

    private fun send(command: Command) = handler.handle(s, command, ctx)

    private fun ok(command: Command): Int = (send(command) as CommandResult.Ok).newId

    private fun refused(reason: Refusal, command: Command) {
        val before = stateHash(s)
        assertEquals(CommandResult.Refused(reason), send(command))
        assertEquals(before, stateHash(s))
    }

    private fun plant(
        id: Int = -1,
        name: String = "Fern",
        growth: Float = 0.1f,
        edible: Float = 3f,
        tolerance: FloatArray = floatArrayOf(2f, 9f, 0f, 3f, 3f),
    ) = PlantSpecies(id, name, 0x112233, growth, 1f, 2f, edible, 4f, Habitat.SHORE, tolerance)

    private fun animal(id: Int = -1, name: String = "Moose", patch: AnimalSpecies.() -> Unit = {}) = AnimalSpecies(
        id, name, 0x112233, intArrayOf(GRASS), IntArray(0), 6f, 4f, 5, 1, 200, 600, 15 * 365, Habitat.LAND, false, 0.03f,
        floatArrayOf(1f, 8f, 3f, 3f, 3f),
    ).apply(patch)

    @Test
    fun `it leaves the commands of others alone`() {
        assertNull(send(Command.UndoPaint))
        assertNull(send(Command.Kill(1)))
    }

    @Test
    fun `a new plant gets the next id`() {
        assertEquals(13, ok(Command.DefinePlant(plant(name = " Fern "))))
        val made = s.plantSpecies[13]
        assertEquals("Fern", made.name)
        assertEquals(0xFF112233.toInt(), made.colour)
        assertEquals(listOf(0.1f, 1f, 2f, 3f, 4f), listOf(made.growth, made.woody, made.fibre, made.edible, made.sap))
        assertEquals(Habitat.SHORE, made.habitat)
        assertTrue(!made.alive)
    }

    @Test
    fun `an edited plant keeps its id and its place`() {
        s.plantSpecies[GRASS].alive = true
        ok(Command.DefinePlant(plant(id = GRASS, name = "Meadow grass", edible = 9f)))
        assertEquals(13, s.plantSpecies.size)
        assertEquals(9f, s.plantSpecies[GRASS].edible)
        assertTrue(s.plantSpecies[GRASS].alive, "the count of NatureSystem is not the player's to change")
    }

    @Test
    fun `plants that are refused`() {
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefinePlant(plant(edible = 10.1f)))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefinePlant(plant(growth = Float.NaN)))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefinePlant(plant(growth = 0f)))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefinePlant(plant(tolerance = floatArrayOf(6f, 5f, 0f, 3f, 3f))))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefinePlant(plant(id = 13)))
        refused(Refusal.NAME_TAKEN, Command.DefinePlant(plant(name = "reed")))
        refused(Refusal.NAME_EMPTY, Command.DefinePlant(plant(name = "  ")))
        while (s.plantSpecies.size < 24) ok(Command.DefinePlant(plant(name = "Fern ${s.plantSpecies.size}")))
        refused(Refusal.LIMIT_REACHED, Command.DefinePlant(plant(name = "One more")))
    }

    @Test
    fun `a new animal can be placed at once`() {
        // Not 0.03, which is only what the form suggests
        val id = ok(Command.DefineAnimal(animal { capShare = 0.07f }))
        assertEquals(14, id)
        assertEquals(0.07f, s.animalSpecies[id].capShare)
        ok(Command.SpawnAnimals(id, s.tile(5, 5), 3))
        assertEquals(3, s.alive(id))
    }

    @Test
    fun `animals that are refused`() {
        fun no(reason: Refusal, patch: AnimalSpecies.() -> Unit) = refused(reason, Command.DefineAnimal(animal(patch = patch)))
        no(Refusal.NO_FOOD_GIVEN) { eatsPlants = IntArray(0) }
        no(Refusal.VALUE_OUT_OF_RANGE) { eatsPlants = intArrayOf(13) }
        no(Refusal.VALUE_OUT_OF_RANGE) { eatsAnimals = intArrayOf(-1) }
        no(Refusal.VALUE_OUT_OF_RANGE) { size = 11f }
        no(Refusal.VALUE_OUT_OF_RANGE) { temper = -1f }
        no(Refusal.VALUE_OUT_OF_RANGE) { speed = -1 }
        no(Refusal.VALUE_OUT_OF_RANGE) { litter = 0 }
        no(Refusal.VALUE_OUT_OF_RANGE) { gestationDays = 0 }
        no(Refusal.VALUE_OUT_OF_RANGE) { matureDays = 0 }
        no(Refusal.VALUE_OUT_OF_RANGE) { lifespanDays = 0 }
        no(Refusal.VALUE_OUT_OF_RANGE) { capShare = 1.1f }
        no(Refusal.VALUE_OUT_OF_RANGE) { tolerance[Tol.SALT_MAX.ordinal] = 12f }
        no(Refusal.VALUE_OUT_OF_RANGE) { tolerance[Tol.WARMTH_MIN.ordinal] = 9f }
        no(Refusal.NAME_TAKEN) { name = "WOLF" }
        no(Refusal.NAME_EMPTY) { name = "" }
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineAnimal(animal(id = 14)))
        while (s.animalSpecies.size < 40) ok(Command.DefineAnimal(animal(name = "Moose ${s.animalSpecies.size}")))
        refused(Refusal.LIMIT_REACHED, Command.DefineAnimal(animal()))
    }

    @Test
    fun `editing a species shifts the living by as much`() {
        s.place(DEER, s.tile(5, 5)) { slot ->
            tolerance[slot * 5 + Tol.OXYGEN_MIN.ordinal] = 2.6f
            tolerance[slot * 5 + Tol.SALT_MAX.ordinal] = 9.8f
            temper[slot] = 4f
            dueTick[slot] = s.tick + 50
            unbornTolerance[slot * 5 + Tol.OXYGEN_MIN.ordinal] = 2.4f
        }
        s.place(GOAT, s.tile(6, 5))
        val old = s.animalSpecies[DEER]
        val changed = animal(id = DEER, name = old.name) {
            old.tolerance.copyInto(tolerance)
            tolerance[Tol.OXYGEN_MIN.ordinal] = 2f
            tolerance[Tol.SALT_MAX.ordinal] = 4f
            temper = 3f
        }
        ok(Command.DefineAnimal(changed))
        assertEquals(1.6f, s.animals.tolerance[Tol.OXYGEN_MIN.ordinal], 1e-4f)
        assertEquals(1.4f, s.animals.unbornTolerance[Tol.OXYGEN_MIN.ordinal], 1e-4f)
        assertEquals(10f, s.animals.tolerance[Tol.SALT_MAX.ordinal])
        assertEquals(2f, s.animals.temper[0], 1e-4f)
        assertEquals(6f, s.animalSpecies[DEER].size)
        assertArrayEquals(s.animalSpecies[GOAT].tolerance, s.animals.tolerance.copyOfRange(5, 10))
        assertEquals(3f, s.animals.temper[1])
    }

    @Test
    fun `spawned animals are grown, well and within three tiles, each where it can live`() {
        ok(Command.SpawnAnimals(DEER, s.tile(10, 10), 100))
        ok(Command.SpawnAnimals(SMALL_FISH, s.tile(20, 8), 20))
        assertEquals(120, s.animals.count)
        val a = s.animals
        for (slot in 0 until 120) {
            val kind = s.animalSpecies[a.species[slot].toInt()]
            val centre = if (slot < 100) s.tile(10, 10) else s.tile(20, 8)
            assertTrue(kotlin.math.abs(a.tile[slot] % 32 - centre % 32) <= 3 && kotlin.math.abs(a.tile[slot] / 32 - centre / 32) <= 3)
            assertEquals(kind.habitat == Habitat.WATER, s.world.water[a.tile[slot]] != 0.toByte())
            assertTrue(s.tick - a.bornTick[slot] in kind.matureDays..kind.lifespanDays * 9 / 10)
            assertEquals(100f, a.health[slot])
            assertEquals(-1, a.owner[slot])
            assertEquals(-1, a.dueTick[slot])
            assertEquals(kind.temper, a.temper[slot])
            assertArrayEquals(kind.tolerance, a.tolerance.copyOfRange(slot * 5, slot * 5 + 5))
        }
        assertTrue((0 until 100).count { a.female[it] } in 30..70)
        assertEquals(120, (0 until 120).map { a.id[it] }.toSet().size)
    }

    @Test
    fun `T-NAT-2 spawning past the cap is refused whole`() {
        while (s.animals.count < 19_950) ok(Command.SpawnAnimals(RABBIT, s.tile(20, 20), minOf(100, 19_950 - s.animals.count)))
        refused(Refusal.ANIMAL_LIMIT, Command.SpawnAnimals(DEER, s.tile(10, 10), 51))
        ok(Command.SpawnAnimals(DEER, s.tile(10, 10), 50))
        refused(Refusal.ANIMAL_LIMIT, Command.SpawnAnimals(DEER, s.tile(10, 10), 1))
    }

    @Test
    fun `spawning that is refused`() {
        refused(Refusal.UNKNOWN_SPECIES, Command.SpawnAnimals(14, 0, 1))
        refused(Refusal.UNKNOWN_SPECIES, Command.SpawnAnimals(-1, 0, 1))
        refused(Refusal.WRONG_HABITAT, Command.SpawnAnimals(DEER, s.tile(3, 8), 1))
        refused(Refusal.WRONG_HABITAT, Command.SpawnAnimals(LARGE_FISH, s.tile(3, 9), 1))
        refused(Refusal.OUT_OF_MAP, Command.SpawnAnimals(DEER, 1024, 1))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.SpawnAnimals(DEER, 0, 0))
        refused(Refusal.VALUE_OUT_OF_RANGE, Command.SpawnAnimals(DEER, 0, 101))
    }

    @Test
    fun `an animal can be edited in every field`() {
        val town = s.addSettlement(s.tile(9, 9))
        val id = s.place(DEER, s.tile(5, 5))
        val patch = AnimalPatch(
            health = 40f,
            energy = 30f,
            ageDays = 900,
            tile = s.tile(7, 5),
            tameOwner = town.id,
            tolerance = mapOf(Tol.POISON_MAX to 6f),
        )
        ok(Command.EditAnimal(id, patch))
        val a = s.animals
        assertEquals(listOf(40f, 30f, 6f), listOf(a.health[0], a.energy[0], a.tolerance[Tol.POISON_MAX.ordinal]))
        assertEquals(listOf(s.tick - 900, s.tile(7, 5), town.id), listOf(a.bornTick[0], a.tile[0], a.owner[0]))
        ok(Command.EditAnimal(id, AnimalPatch(tameOwner = -1)))
        assertEquals(-1, a.owner[0])
        assertEquals(40f, a.health[0])
    }

    @Test
    fun `edits that are refused`() {
        val id = s.place(DEER, s.tile(5, 5))
        refused(Refusal.NOT_FOUND, Command.EditAnimal(999, AnimalPatch(health = 5f)))
        fun no(reason: Refusal, patch: AnimalPatch) = refused(reason, Command.EditAnimal(id, patch))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(health = 101f))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(energy = -1f))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(health = 5f, ageDays = -1))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(ageDays = 200 * 365))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(tolerance = mapOf(Tol.SALT_MAX to 10.5f)))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(tolerance = mapOf(Tol.WARMTH_MIN to 9.5f)))
        no(Refusal.VALUE_OUT_OF_RANGE, AnimalPatch(tile = 5000))
        no(Refusal.WRONG_HABITAT, AnimalPatch(health = 5f, tile = s.tile(5, 8)))
        no(Refusal.NOT_FOUND, AnimalPatch(tameOwner = 77))
    }

    @Test
    fun `a removed animal leaves nothing behind`() {
        val id = s.place(DEER, s.tile(5, 5))
        ok(Command.RemoveAnimal(id))
        assertEquals(0, s.animals.count)
        assertEquals(0, s.world.carrion.sum())
        refused(Refusal.NOT_FOUND, Command.RemoveAnimal(id))
    }

    @Test
    fun `painting plants goes through the handler`() {
        ok(Command.SetPlants(intArrayOf(s.tile(5, 5)), GRASS, 50))
        assertEquals(50, s.biomass(GRASS, s.tile(5, 5)))
        refused(Refusal.UNKNOWN_SPECIES, Command.SetPlants(intArrayOf(0), 30, 50))
    }
}
