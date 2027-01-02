package game.perpetual.core.world

import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.math.abs

class PaintHandlerTest {
    private val handler = PaintHandler()

    /** Notes the tiles around which the tags were worked out again. */
    private class Recorder : ResourceIndex by FakeResources() {
        val near = ArrayList<List<Int>>()

        override fun rebuildNear(state: SimState, tiles: IntArray) {
            near += tiles.toList()
        }
    }

    private val recorder = Recorder()
    private val context = object : SimContext by makeContext() {
        override val resources = recorder
    }

    private fun river(id: Int) = WaterBody(id, "River $id", WaterKind.RIVER, 0f, 0f, 1f, 5f, emptyDays = 0)

    private fun species(id: Int, habitat: Habitat) = PlantSpecies(id, "P$id", 0, 1f, 1f, 1f, 1f, 1f, habitat, FloatArray(5))

    /** 24 materials, one river, a land plant (0) and a water plant (1). */
    private fun state(patch: SimState.() -> Unit = {}) = makeState {
        world.materials.clear()
        world.materials += loadMaterials()
        world.bodies += river(1)
        plantSpecies += species(0, Habitat.LAND)
        plantSpecies += species(1, Habitat.WATER)
        patch()
    }

    private fun SimState.send(command: Command) = handler.handle(this, command, context)

    private fun SimState.ok(command: Command) = send(command) as CommandResult.Ok

    private fun SimState.refused(reason: Refusal, command: Command) {
        val before = stateHash(this)
        assertEquals(CommandResult.Refused(reason), send(command))
        assertEquals(before, stateHash(this), "a refused command changes nothing")
    }

    private fun SimState.site(t: Int, type: SiteType = SiteType.HUT) {
        world.siteType[t] = type.ordinal.toByte()
        world.siteLevel[t] = 2
        world.siteCondition[t] = 90
        world.tended[t] = 40
    }

    private fun SimState.plant(t: Int, species: Int, biomass: Int) {
        plants[t * 24 + species] = biomass.toByte()
    }

    private fun SimState.plantAt(t: Int, species: Int) = plants[t * 24 + species].toInt()

    @Test
    fun `commands of others are left to them`() {
        val s = state()
        for (c in listOf(Command.RemoveAnimal(1), Command.Heal(1), Command.EditTile(1))) {
            assertNull(s.send(c))
        }
    }

    // ---- Paint

    @Test
    fun `painting land changes only the listed tiles`() {
        val s = state {
            for (t in 0 until world.tiles) {
                world.mined[t] = 30
                site(t)
                plant(t, 0, 50)
            }
            world.water[5] = 1
            world.water[6] = 1
        }
        val expected = state {
            for (t in 0 until world.tiles) {
                world.mined[t] = 30
                site(t)
                plant(t, 0, 50)
            }
            world.water[6] = 1
            for (t in listOf(5, 7)) {
                world.material[t] = 11
                world.mined[t] = 0
                world.siteType[t] = 0
                world.siteLevel[t] = 0
                world.siteCondition[t] = 0
                world.tended[t] = 0
            }
        }
        assertEquals(CommandResult.Ok(), s.send(Command.Paint(intArrayOf(5, 7), 11)))
        assertEquals(stateHash(expected), stateHash(s))
        assertEquals(listOf(listOf(5, 7)), recorder.near)
    }

    @Test
    fun `painting land is refused`() {
        val s = state()
        s.refused(Refusal.UNKNOWN_MATERIAL, Command.Paint(intArrayOf(1), 24))
        s.refused(Refusal.UNKNOWN_MATERIAL, Command.Paint(intArrayOf(1), -1))
        s.refused(Refusal.OUT_OF_MAP, Command.Paint(intArrayOf(1, 256), 2))
        s.refused(Refusal.OUT_OF_MAP, Command.Paint(intArrayOf(-1), 2))
        s.refused(Refusal.EMPTY_SELECTION, Command.Paint(intArrayOf(), 2))
        s.refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
        assertEquals(emptyList<List<Int>>(), recorder.near)
    }

    // ---- Water

    @Test
    fun `water on land removes land plants, the site and the fire`() {
        val s = state {
            world.material[3] = 9
            world.fireDays[3] = 4
            world.litByPerson[3] = 1
            site(3)
            plant(3, 0, 60)
            plant(3, 1, 20)
            plant(4, 0, 60)
            world.bodies += WaterBody(2, "Pond", WaterKind.LAKE, 0f, 0f, 1f, 6f)
        }
        s.ok(Command.PaintWater(intArrayOf(3), 2))
        assertEquals(2, s.world.water[3].toInt())
        assertEquals(9, s.world.material[3].toInt())
        assertEquals(0, s.world.fireDays[3].toInt())
        assertEquals(0, s.world.litByPerson[3].toInt())
        assertEquals(
            listOf(0, 0, 0, 0),
            listOf(s.world.siteType[3], s.world.siteLevel[3], s.world.siteCondition[3], s.world.tended[3]).map {
                it.toInt()
            },
        )
        assertEquals(0, s.plantAt(3, 0))
        assertEquals(20, s.plantAt(3, 1))
        assertEquals(60, s.plantAt(4, 0))
        assertEquals(0, s.world.body(2)!!.emptyDays)
        assertEquals(listOf(listOf(3)), recorder.near)
    }

    @Test
    fun `changing the body of water keeps a bridge`() {
        val s = state {
            world.bodies += river(2)
            world.water[3] = 1
            site(3, SiteType.BRIDGE)
        }
        s.ok(Command.PaintWater(intArrayOf(3), 2))
        assertEquals(SiteType.BRIDGE.ordinal, s.world.siteType[3].toInt())
        assertEquals(40, s.world.tended[3].toInt())
    }

    @Test
    fun `taking water off restores the land and removes what needs water`() {
        val s = state {
            world.material[3] = 9
            world.water[3] = 1
            site(3, SiteType.BRIDGE)
            plant(3, 1, 20)
            site(4)
            plant(4, 0, 30)
        }
        s.ok(Command.PaintWater(intArrayOf(3, 4), 0))
        assertEquals(0, s.world.water[3].toInt())
        assertEquals(9, s.world.material[3].toInt())
        assertEquals(0, s.world.siteType[3].toInt())
        assertEquals(0, s.plantAt(3, 1))
        // Tile 4 was dry: nothing of it changes
        assertEquals(SiteType.HUT.ordinal, s.world.siteType[4].toInt())
        assertEquals(30, s.plantAt(4, 0))
    }

    @Test
    fun `painting water is refused`() {
        val s = state()
        s.refused(Refusal.UNKNOWN_BODY, Command.PaintWater(intArrayOf(1), 2))
        s.refused(Refusal.UNKNOWN_BODY, Command.PaintWater(intArrayOf(1), -1))
        s.refused(Refusal.UNKNOWN_BODY, Command.PaintWater(intArrayOf(1), 257))
        s.refused(Refusal.OUT_OF_MAP, Command.PaintWater(intArrayOf(256), 1))
        s.refused(Refusal.EMPTY_SELECTION, Command.PaintWater(intArrayOf(), 1))
        s.refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
    }

    @Test
    fun `a new body takes the lowest free id and is a copy`() {
        val s = state { world.bodies += river(3) }
        val given = WaterBody(-1, "Brine", WaterKind.LAKE, 9f, 1f, 2f, 3f, emptyDays = 5)
        assertEquals(CommandResult.Ok(2), s.send(Command.CreateWater(given)))
        assertEquals(listOf(1, 2, 3), s.world.bodies.map { it.id })
        val made = s.world.body(2)!!
        assertNotSame(given, made)
        assertEquals(
            listOf("Brine", WaterKind.LAKE, 9f, 1f, 2f, 3f, -1),
            made.run {
                listOf(name, kind, salt, poison, acid, nourishment, emptyDays)
            },
        )
    }

    @Test
    fun `there are at most 200 bodies, and ids above 127 can be painted`() {
        val s = state { for (id in 2..199) world.bodies += river(id) }
        assertEquals(CommandResult.Ok(200), s.send(Command.CreateWater(river(-1))))
        s.ok(Command.PaintWater(intArrayOf(9), 200))
        assertEquals(200, s.world.water[9].toInt() and 0xFF)
        s.refused(Refusal.LIMIT_REACHED, Command.CreateWater(river(-1)))
    }

    @Test
    fun `water values must be from 0 to 10`() {
        val s = state()
        for (bad in listOf(-0.1f, 10.1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            for (field in 0..3) {
                val v = FloatArray(4) { if (it == field) bad else 1f }
                s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.CreateWater(WaterBody(-1, "x", WaterKind.LAKE, v[0], v[1], v[2], v[3])))
                s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditWater(WaterBody(1, "x", WaterKind.LAKE, v[0], v[1], v[2], v[3])))
            }
        }
        s.ok(Command.CreateWater(WaterBody(-1, "edge", WaterKind.SEA, 0f, 10f, 0f, 10f)))
    }

    @Test
    fun `editing a body changes its name, kind and values`() {
        val s = state()
        val body = s.world.body(1)!!
        s.ok(Command.EditWater(WaterBody(1, "Dead Sea", WaterKind.SEA, 10f, 2f, 3f, 0f)))
        assertEquals(
            listOf("Dead Sea", WaterKind.SEA, 10f, 2f, 3f, 0f, 0),
            body.run {
                listOf(name, kind, salt, poison, acid, nourishment, emptyDays)
            },
        )
        s.refused(Refusal.UNKNOWN_BODY, Command.EditWater(river(2)))
    }

    // ---- People and animals on painted water

    private fun SimState.animals() {
        fun kind(id: Int, habitat: Habitat, flies: Boolean) =
            AnimalSpecies(id, "A$id", 0, IntArray(0), IntArray(0), 1f, 1f, 1, 1, 1, 1, 1, habitat, flies, 0.1f, FloatArray(5))
        animalSpecies += kind(0, Habitat.LAND, false)
        animalSpecies += kind(1, Habitat.WATER, false)
        animalSpecies += kind(2, Habitat.SHORE, false)
        animalSpecies += kind(3, Habitat.LAND, true)
    }

    private fun SimState.animal(species: Int, tile: Int): Int {
        val id = nextId++
        val slot = animals.add(id)
        animals.species[slot] = species.toByte()
        animals.tile[slot] = tile
        animals.health[slot] = 100f
        return id
    }

    private fun SimState.personTile(id: Int) = humans.tile[humans.slotOf(id)]

    private fun SimState.personHealth(id: Int) = humans.health[humans.slotOf(id)]

    private fun SimState.animalTile(id: Int) = animals.tile[animals.slotOf(id)]

    private fun SimState.animalHealth(id: Int) = animals.health[animals.slotOf(id)]

    private fun at(x: Int, y: Int) = y * 16 + x

    /** The square of tiles within [radius] of (8, 8), from its middle outwards, so that the near ones are painted first. */
    private fun square(radius: Int) = (0 until 256)
        .filter { maxOf(abs(it % 16 - 8), abs(it / 16 - 8)) <= radius }
        .sortedBy { maxOf(abs(it % 16 - 8), abs(it / 16 - 8)) }
        .toIntArray()

    @Test
    fun `people and land animals go to the nearest land once the whole stroke is painted`() {
        val s = state { animals() }
        val person = s.makeHuman { tile[it] = at(8, 8) }
        val beast = s.animal(0, at(9, 8))
        val dry = s.makeHuman { tile[it] = at(1, 1) }
        s.ok(Command.PaintWater(square(2), 1))
        // The lowest index among the land tiles at the shortest distance
        assertEquals(at(5, 5), s.personTile(person))
        assertEquals(at(11, 6), s.animalTile(beast))
        assertEquals(at(1, 1), s.personTile(dry))
        assertEquals(100f, s.personHealth(person))
        assertEquals(100f, s.animalHealth(beast))
    }

    @Test
    fun `they drown when there is no land within 3 tiles, and undo does not revive them`() {
        val s = state { animals() }
        val person = s.makeHuman { tile[it] = at(8, 8) }
        val beast = s.animal(0, at(8, 8))
        s.ok(Command.PaintWater(square(3), 1))
        assertEquals(at(8, 8), s.personTile(person))
        assertEquals(1, s.humans.count)
        assertEquals(1, s.animals.count)
        assertEquals(0f, s.personHealth(person))
        assertEquals(0f, s.animalHealth(beast))
        val slot = s.humans.slotOf(person)
        assertEquals(1000f, s.humans.harm[slot * DeathCause.entries.size + DeathCause.ACCIDENT.ordinal])
        s.ok(Command.UndoPaint)
        assertEquals(0f, s.personHealth(person))
        assertEquals(0f, s.animalHealth(beast))
    }

    @Test
    fun `fish, shore animals, flyers, people away and those already on water are left alone`() {
        val s = state {
            animals()
            tick = 10
            world.water[at(0, 0)] = 1
        }
        val others = listOf(1, 2, 3).map { s.animal(it, at(8, 8)) }
        val away = s.makeHuman { slot ->
            tile[slot] = at(8, 8)
            awayUntil[slot] = 11
        }
        val boat = s.makeHuman { tile[it] = at(0, 0) }
        s.ok(Command.PaintWater(square(4) + at(0, 0), 1))
        for (id in others) assertEquals(at(8, 8) to 100f, s.animalTile(id) to s.animalHealth(id))
        assertEquals(at(8, 8) to 100f, s.personTile(away) to s.personHealth(away))
        assertEquals(at(0, 0) to 100f, s.personTile(boat) to s.personHealth(boat))
    }

    @Test
    fun `undo that turns land back into water moves those on it`() {
        val s = state {
            animals()
            for (t in square(1)) world.water[t] = 1
        }
        s.ok(Command.Paint(square(1), 0))
        val person = s.makeHuman { tile[it] = at(8, 8) }
        val beast = s.animal(0, at(9, 9))
        s.ok(Command.UndoPaint)
        assertEquals(at(6, 6), s.personTile(person))
        assertEquals(at(10, 8), s.animalTile(beast))
    }

    @Test
    fun `undo that puts the water back under a bridge leaves those on the bridge`() {
        val s = state {
            animals()
            world.water[at(8, 8)] = 1
            site(at(8, 8), SiteType.BRIDGE)
        }
        s.ok(Command.Paint(intArrayOf(at(8, 8)), 0))
        val person = s.makeHuman { tile[it] = at(8, 8) }
        val beast = s.animal(0, at(8, 8))
        s.ok(Command.UndoPaint)
        assertEquals(SiteType.BRIDGE.ordinal, s.world.siteType[at(8, 8)].toInt())
        assertEquals(at(8, 8), s.personTile(person))
        assertEquals(at(8, 8), s.animalTile(beast))
    }

    // ---- Air

    @Test
    fun `air sets the base and the current value of what is given`() {
        val s = state { world.air = world.air.copy(oxygen = 6f, rain = 4f) }
        s.ok(Command.SetAir(AirPatch(oxygen = 3f, warmth = 10f)))
        assertEquals(listOf(3f, 4f, 0f, 10f, 4f), s.world.air.run { listOf(oxygen, carbonDioxide, poison, warmth, rain) })
        assertEquals(listOf(3f, 4f, 0f, 10f, 5f), s.world.airBase.run { listOf(oxygen, carbonDioxide, poison, warmth, rain) })
        s.ok(Command.SetAir(AirPatch(carbonDioxide = 0f, poison = 1f, rain = 10f)))
        assertEquals(listOf(3f, 0f, 1f, 10f, 10f), s.world.air.run { listOf(oxygen, carbonDioxide, poison, warmth, rain) })
        assertEquals(s.world.air, s.world.airBase)
    }

    @Test
    fun `air values must be from 0 to 10`() {
        val s = state()
        for (bad in listOf(-1f, 10.5f, Float.NaN)) {
            val patches = listOf(
                AirPatch(oxygen = bad),
                AirPatch(carbonDioxide = bad),
                AirPatch(poison = bad),
                AirPatch(warmth = bad),
                AirPatch(oxygen = 5f, rain = bad),
            )
            for (p in patches) s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.SetAir(p))
        }
    }

    // ---- Materials

    private fun material(id: Int = -1, name: String = "Glass", value: Float = 3f, deposit: Float = 2f) =
        Material(id, name, 0x123456, value, value, value, value, value, FloatArray(Deposit.entries.size) { deposit })

    @Test
    fun `a new material is added after the others`() {
        val s = state()
        val given = material()
        assertEquals(CommandResult.Ok(24), s.send(Command.DefineMaterial(given)))
        val made = s.world.materials[24]
        given.deposits[0] = 9f
        assertEquals(
            listOf(24, "Glass", 0xFF123456.toInt(), 3f, 3f, 3f, 3f, 3f),
            made.run {
                listOf(id, name, colour, hardness, edge, fertility, poison, fuel)
            },
        )
        assertArrayEquals(FloatArray(12) { 2f }, made.deposits)
    }

    @Test
    fun `editing a material changes it in place, keeping its own name`() {
        val s = state()
        val old = s.world.materials[2]
        assertEquals(CommandResult.Ok(), s.send(Command.DefineMaterial(material(2, "Sand", value = 10f, deposit = 0f))))
        assertEquals(24, s.world.materials.size)
        assertEquals(listOf(2, "Sand", 10f, 10f), old.run { listOf(id, name, hardness, fuel) })
    }

    @Test
    fun `materials are refused`() {
        val s = state()
        s.refused(Refusal.NAME_EMPTY, Command.DefineMaterial(material(name = "  ")))
        s.refused(Refusal.NAME_TAKEN, Command.DefineMaterial(material(name = " loam ")))
        s.refused(Refusal.NAME_TAKEN, Command.DefineMaterial(material(2, "Clay")))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(material(value = 10.1f)))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(material(deposit = -1f)))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(material(value = Float.NaN)))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(material(id = 24)))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(material(id = -2)))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.DefineMaterial(Material(-1, "x", 0, 1f, 1f, 1f, 1f, 1f, FloatArray(3))))
    }

    @Test
    fun `there are at most 200 materials`() {
        val s = state()
        for (i in 24 until 200) assertEquals(CommandResult.Ok(i), s.send(Command.DefineMaterial(material(name = "M$i"))))
        s.refused(Refusal.LIMIT_REACHED, Command.DefineMaterial(material(name = "one more")))
        s.ok(Command.DefineMaterial(material(199, "M199 changed")))
        s.ok(Command.Paint(intArrayOf(0), 199))
        assertEquals(199, s.world.material[0].toInt() and 0xFF)
    }

    // ---- Undo

    @Test
    fun `undo restores material, water, plants, site and what was mined`() {
        val make = {
            state {
                for (t in 0 until 8) {
                    world.material[t] = 15
                    world.mined[t] = 40
                    site(t)
                    plant(t, 0, 50)
                }
                world.water[1] = 1
                plant(1, 0, 0)
                plant(1, 1, 30)
                site(1, SiteType.BRIDGE)
            }
        }
        val s = make()
        // A tile listed twice is restored to what it was before the stroke
        s.ok(Command.Paint(intArrayOf(0, 1, 0), 2))
        s.ok(Command.PaintWater(intArrayOf(2, 3), 1))
        s.ok(Command.PaintWater(intArrayOf(1), 0))
        repeat(3) { assertEquals(CommandResult.Ok(), s.send(Command.UndoPaint)) }
        // Work on a field is lost when its site changes and changes back
        val expected = make().apply { for (t in listOf(0, 1, 2, 3)) world.tended[t] = 0 }
        assertEquals(stateHash(expected), stateHash(s))
        assertEquals(listOf(1), recorder.near[3])
        s.refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
    }

    @Test
    fun `undo leaves other tiles and an unchanged site alone`() {
        val s = state {
            site(0)
            world.water[0] = 1
            world.bodies += river(2)
        }
        s.ok(Command.PaintWater(intArrayOf(0), 2))
        s.world.material[9] = 7
        s.world.fireDays[9] = 3
        s.ok(Command.UndoPaint)
        assertEquals(1, s.world.water[0].toInt())
        assertEquals(40, s.world.tended[0].toInt())
        assertEquals(7, s.world.material[9].toInt())
        assertEquals(3, s.world.fireDays[9].toInt())
    }

    @Test
    fun `undo that brings water back puts out a later fire`() {
        val s = state { world.water[0] = 1 }
        s.ok(Command.PaintWater(intArrayOf(0), 0))
        s.world.fireDays[0] = 3
        s.world.litByPerson[0] = 1
        s.ok(Command.UndoPaint)
        assertEquals(0, s.world.fireDays[0].toInt())
        assertEquals(0, s.world.litByPerson[0].toInt())
    }

    @Test
    fun `only the last 20 strokes can be undone`() {
        val s = state()
        for (i in 0 until 25) s.ok(Command.Paint(intArrayOf(i), 2))
        repeat(20) { s.ok(Command.UndoPaint) }
        s.refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
        assertEquals((0 until 5).toList(), (0 until 256).filter { s.world.material[it] == 2.toByte() })
    }

    @Test
    fun `the stroke is remembered even if the caller reuses its list`() {
        val s = state()
        val tiles = intArrayOf(4)
        s.ok(Command.Paint(tiles, 2))
        tiles[0] = 5
        s.ok(Command.UndoPaint)
        assertEquals(0, s.world.material[4].toInt())
    }

    @Test
    fun `undo puts a deleted body back`() {
        val s = state { world.water[0] = 1 }
        val body = s.world.body(1)!!
        s.ok(Command.PaintWater(intArrayOf(0), 0))
        body.emptyDays = 1
        s.world.bodies.clear()
        s.ok(Command.UndoPaint)
        assertEquals(1, s.world.water[0].toInt())
        assertEquals(listOf(body), s.world.bodies.toList())
        assertEquals(0, body.emptyDays)
    }

    @Test
    fun `a deleted body whose id was taken comes back under another, in older strokes too`() {
        val s = state {
            world.water[0] = 1
            world.water[1] = 1
        }
        s.ok(Command.PaintWater(intArrayOf(1), 0))
        s.ok(Command.PaintWater(intArrayOf(0), 0))
        s.world.bodies.clear()
        assertEquals(CommandResult.Ok(1), s.send(Command.CreateWater(WaterBody(-1, "New", WaterKind.LAKE, 1f, 1f, 1f, 1f))))
        s.ok(Command.UndoPaint)
        s.ok(Command.UndoPaint)
        assertEquals(listOf("New", "River 1"), s.world.bodies.map { it.name })
        assertEquals(listOf(2, 2), listOf(s.world.water[0].toInt(), s.world.water[1].toInt()))
        assertEquals(5f, s.world.body(2)!!.nourishment)
    }

    @Test
    fun `a new world does not inherit the strokes of another`() {
        state().ok(Command.Paint(intArrayOf(0), 2))
        state().refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
    }

    // ---- Plants

    @Test
    fun `plants are set on the tiles that suit them, and the tags there are worked out again`() {
        val s = state { world.water[6] = 1 }
        s.ok(Command.SetPlants(intArrayOf(5, 6), 0, 40))
        assertEquals(listOf(40, 0), listOf(s.plantAt(5, 0), s.plantAt(6, 0)))
        assertEquals(listOf(listOf(5, 6)), recorder.near)
        s.refused(Refusal.UNKNOWN_SPECIES, Command.SetPlants(intArrayOf(5), 9, 40))
        s.refused(Refusal.WRONG_HABITAT, Command.SetPlants(intArrayOf(6), 0, 40))
        s.refused(Refusal.VALUE_OUT_OF_RANGE, Command.SetPlants(intArrayOf(5), 0, 101))
        s.refused(Refusal.OUT_OF_MAP, Command.SetPlants(intArrayOf(5, 256), 0, 40))
        s.refused(Refusal.EMPTY_SELECTION, Command.SetPlants(intArrayOf(), 0, 40))
    }

    @Test
    fun `undo takes back plant strokes in turn with the others, and a refused one leaves nothing to undo`() {
        val s = state {
            world.water[6] = 1
            for (t in 0 until world.tiles) plant(t, if (t == 6) 1 else 0, 20)
        }
        val before = stateHash(s)
        s.ok(Command.SetPlants(intArrayOf(5, 7), 0, 90))
        s.ok(Command.Paint(intArrayOf(5), 11))
        s.ok(Command.SetPlants(intArrayOf(5, 6, 7), -1, 0))
        assertEquals(listOf(0, 0, 0, 20), listOf(s.plantAt(5, 0), s.plantAt(6, 1), s.plantAt(7, 0), s.plantAt(8, 0)))
        s.refused(Refusal.WRONG_HABITAT, Command.SetPlants(intArrayOf(6), 0, 40))

        s.ok(Command.UndoPaint)
        assertEquals(listOf(90, 20, 90), listOf(s.plantAt(5, 0), s.plantAt(6, 1), s.plantAt(7, 0)))
        assertEquals(11, s.world.material[5].toInt())
        s.ok(Command.UndoPaint)
        s.ok(Command.UndoPaint)
        assertEquals(before, stateHash(s))
        s.refused(Refusal.NOTHING_TO_UNDO, Command.UndoPaint)
    }

    @Test
    fun `undo of a plant stroke puts back the plants and nothing else`() {
        val s = state()
        s.ok(Command.SetPlants(intArrayOf(5), 0, 90))
        s.world.mined[5] = 30
        s.world.fireDays[5] = 2
        s.world.material[5] = 11
        s.site(5)
        val expected = state {
            world.mined[5] = 30
            world.fireDays[5] = 2
            world.material[5] = 11
            site(5)
        }
        s.ok(Command.UndoPaint)
        assertEquals(stateHash(expected), stateHash(s))
    }
}
