package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.waterHarm
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** New strains in a settlement: `0.00001 x members x route factor` a day (spec 4.13). */
class NewStrainTest {
    /** The chances asked for, in the order of [Route], for a settlement of 30 on its home tile. */
    private fun chances(tree: TechTree = fixtureTree, patch: SimState.() -> Unit = {}): List<Float> {
        val s = makeState(side = 32, tree = tree)
        s.addMembers(s.addTown(), 30)
        s.patch()
        val rng = ScriptRng()
        DiseaseSystem().update(s, ScriptContext(s, rng))
        return rng.asked
    }

    private val base = 0.00001f * 30

    private fun SimState.addAnimal(id: Int, species: Int, tile: Int, owner: Int = -1) {
        val slot = animals.add(id)
        animals.species[slot] = species.toByte()
        animals.tile[slot] = tile
        animals.owner[slot] = owner
    }

    private fun SimState.addWater(tile: Int, salt: Float = 0f, poison: Float = 4f): WaterBody {
        val body = WaterBody(1, "Pool", WaterKind.LAKE, salt, poison, 0f, 0f)
        world.bodies += body
        world.water[tile] = 1
        return body
    }

    @Test
    fun `contact grows with the people in the home block, and water is doubled without drains`() {
        val asked = chances()
        assertEquals(4, asked.size)
        assertEquals(base * 30 / 60, asked[Route.CONTACT.ordinal], 1e-8f)
        assertEquals(base * 2, asked[Route.WATER.ordinal], 1e-8f)
        assertEquals(0f, asked[Route.ANIMAL.ordinal])
        assertEquals(0f, asked[Route.FOOD.ordinal])
    }

    @Test
    fun `harm in the drinking water near home raises the chance of water-borne disease`() {
        var harm = 0f
        val near = chances { harm = waterHarm(addWater(settlements[0].home + 3)) }
        assertEquals(base * (1 + 5 * harm) * 2, near[Route.WATER.ordinal], 1e-8f)
        val salty = chances { addWater(settlements[0].home + 3, salt = 8f) }
        assertEquals(base * 2, salty[Route.WATER.ordinal], 1e-8f, "nobody drinks salt water")
        val far = chances { addWater(settlements[0].home + 6) }
        assertEquals(base * 2, far[Route.WATER.ordinal], 1e-8f, "not within 5")
    }

    @Test
    fun `drains known to a member take the doubling away`() {
        val drain = ActionDef(6, "drain", Purpose.HEALTH, Mode.PREVENT, tier = 3, givenBy = 6)
        val sewers = TechNode(
            6, "sewers", "Sewers", 3, IntArray(0), emptyList(), emptyList(), IntArray(0), intArrayOf(6), IntArray(0), true, 6, 0.001f,
        )
        val tree = TechTree(fixtureTree.nodes + sewers, fixtureTree.actions + drain, fixtureTree.phenomena, 2)
        assertEquals(base * 2, chances(tree)[Route.WATER.ordinal], 1e-8f)
        assertEquals(base, chances(tree) { humans.known[0] = 1L shl 6 }[Route.WATER.ordinal], 1e-8f)
    }

    @Test
    fun `animal disease grows with the tame animals of the settlement and the rats at home`() {
        val asked = chances {
            val home = settlements[0].home
            repeat(3) { addAnimal(100 + it, species = 2, tile = 0, owner = settlements[0].id) }
            addAnimal(200, species = 2, tile = home) // wild
            addAnimal(201, species = 7, tile = home + 2)
            addAnimal(202, species = 7, tile = home + 3) // too far
        }
        assertEquals(base * 4 / 20, asked[Route.ANIMAL.ordinal], 1e-8f)
    }

    @Test
    fun `food disease grows with the share of a month's food that spoiled`() {
        val asked = chances { settlements[0].spoiledFood = 300f }
        assertEquals(base * 300 / (30 * 30), asked[Route.FOOD.ordinal], 1e-8f)
    }

    @Test
    fun `a new strain begins with one sick member`() {
        val s = makeState(side = 32)
        s.addMembers(s.addTown(), 30)
        DiseaseSystem().update(s, ScriptContext(s, ScriptRng { it > 0.0001f && it < 0.0002f }))
        assertEquals(Route.CONTACT, s.strains[0]!!.route)
        assertEquals(1, s.sick())
        assertNull(s.strains[1])
    }

    @Test
    fun `no strain is made when nobody can catch it`() {
        val s = makeState(side = 32)
        val slots = s.addMembers(s.addTown(), 6)
        s.addStrain(7, days = 60)
        for (slot in slots) infect(s, slot, 7)
        // Yes only to the roll for a water-borne strain, 0.00001 x 6 x 2
        val rng = ScriptRng { it > 0.0001f && it < 0.0002f }
        DiseaseSystem().update(s, ScriptContext(s, rng))
        assertEquals(1, rng.asked.count { it > 0.0001f && it < 0.0002f })
        assertEquals(listOf(7), s.strains.indices.filter { s.strains[it] != null })
    }
}
