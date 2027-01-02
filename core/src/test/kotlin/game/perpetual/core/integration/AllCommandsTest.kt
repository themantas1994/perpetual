package game.perpetual.core.integration

import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/**
 * T-GOD-1 over all three handlers: the game's simulation takes every type of command that there is, each succeeds at least once and
 * changes the world, and the world lives on afterwards. The tests of each handler have the refusals.
 */
class AllCommandsTest {
    private val s: SimState = makeState(32)
    private val simulation: Simulation = newSimulation(s, strict = true)
    private val given = HashSet<Class<*>>()

    private fun tile(x: Int, y: Int): TileIndex = y * 32 + x

    private fun ok(command: Command): Int {
        val before = stateHash(s)
        val result = simulation.apply(command)
        assertEquals(CommandResult.Ok::class, result::class, "${command.javaClass.simpleName}: $result")
        assertNotEquals(before, stateHash(s), "${command.javaClass.simpleName} changed nothing")
        given += command.javaClass
        return (result as CommandResult.Ok).newId
    }

    @Test
    fun `what the player builds and paints is within reach at once`() {
        fun water(at: TileIndex) = simulation.context.resources.distance(ResourceTag.FRESH_WATER, at)
        s.world.moisture.fill(50)
        assertEquals(255, water(tile(10, 10)))
        ok(Command.EditSite(tile(10, 10), SiteType.WELL, 1, 100))
        assertEquals(listOf(0, 3), listOf(water(tile(10, 10)), water(tile(13, 10))))
        ok(Command.EditSite(tile(10, 10), SiteType.NONE, 0, 0))
        assertEquals(255, water(tile(10, 10)))
        ok(Command.EditSite(tile(10, 10), SiteType.WELL, 1, 100))
        ok(Command.EditTile(tile(10, 10), moisture = 5))
        assertEquals(255, water(tile(10, 10)), "a dry well")
    }

    @Test
    fun `T-GOD-1 every type of command has a handler and succeeds`() {
        val loam = s.world.materials[0]
        val sand = loam.run { Material(-1, "Sand", colour, 1f, 0f, 1f, 0f, 0f, FloatArray(12)) }
        val lake = ok(Command.CreateWater(WaterBody(-1, "Lake", WaterKind.LAKE, 0f, 0f, 1f, 6f)))
        ok(Command.PaintWater(IntArray(8) { tile(20 + it % 4, 10 + it / 4) }, lake))
        ok(Command.EditWater(WaterBody(lake, "Long lake", WaterKind.LAKE, 1f, 0f, 1f, 6f)))
        ok(Command.Paint(intArrayOf(tile(2, 2)), ok(Command.DefineMaterial(sand))))
        ok(Command.UndoPaint)
        ok(Command.SetAir(AirPatch(rain = 7f)))
        val grass = s.plantSpecies[0].run {
            PlantSpecies(-1, "Clover", colour, growth, woody, fibre, edible, sap, habitat, tolerance.copyOf())
        }
        ok(Command.SetPlants(IntArray(200) { tile(it % 20, 12 + it / 20) }, ok(Command.DefinePlant(grass)), 60))
        val goat = s.animalSpecies[1].run {
            AnimalSpecies(
                -1, "Ibex", colour, eatsPlants, eatsAnimals, size, temper, speed, litter, gestationDays, matureDays, lifespanDays, habitat,
                flies, capShare, tolerance.copyOf(),
            )
        }
        ok(Command.SpawnAnimals(ok(Command.DefineAnimal(goat)), tile(8, 16), 10))
        ok(Command.EditAnimal(s.animals.id[0], AnimalPatch(health = 60f)))
        ok(Command.RemoveAnimal(s.animals.id[1]))

        val people = List(6) { ok(Command.PlaceHuman(tile(16, 14), if (it % 2 == 0) Sex.F else Sex.M, 25f, perpetual = false)) }
        ok(Command.EditHuman(people[0], HumanPatch(name = "Ona", health = 40f)))
        ok(Command.Heal(people[0]))
        ok(Command.GrantNode(people[0], s.tree.node("speech").index))
        ok(Command.ForgetNode(people[0], s.tree.node("speech").index))
        s.minds.getValue(people[1]).memories += Memory(0, EventKind.JOURNEY, -1, 0, null, 10, 30f)
        ok(Command.EditMemory(people[1], 0))
        ok(Command.SetPerpetual(people[2], true))
        ok(Command.Kill(people[2]))
        ok(Command.RemoveSoul(s.soulQueue.single()))
        s.records += Record(s.nextId++, 0, tile(16, 15), 0, RecordMaterial.STONE, people[0], 0, 100f)
        ok(Command.RemoveRecord(s.records.single().id))
        ok(Command.EditSite(tile(15, 15), SiteType.HUT, 1, 100))
        ok(Command.EditTile(tile(3, 3), moisture = 20, hold = true))
        simulation.step()
        ok(Command.EditSettlement(s.settlements.single().id, SettlementPatch(name = "Oba", stock = mapOf(Good.FOOD to 100f))))
        ok(Command.SetPlants(IntArray(9) { tile(17 + it % 3, 11 + it / 3) }, 5, 90))
        // The fire before the flood, which would put it out
        for (kind in DisasterKind.entries.sortedByDescending { it == DisasterKind.FIRE }) {
            ok(Command.Disaster(kind, if (kind == DisasterKind.DISEASE) s.humans.tile[0] else tile(18, 12), 3))
        }

        val all = Command::class.java.declaredClasses.filter { Command::class.java.isAssignableFrom(it) }.toSet()
        assertEquals(emptySet<String>(), (all - given).map { it.simpleName }.toSet())
        repeat(400) { simulation.step() }
    }
}
