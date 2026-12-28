package game.perpetual.app.screens.laws

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LawsTest {
    @Test
    fun `oxygen says who can breathe and what can burn`() {
        assertEquals(AirNote.NO_BREATH, airNote(AirValue.OXYGEN, 2.9f))
        assertEquals(AirNote.NO_FIRE, airNote(AirValue.OXYGEN, 3f))
        assertEquals(AirNote.NO_FIRE, airNote(AirValue.OXYGEN, 4.9f))
        assertEquals(AirNote.FIRE, airNote(AirValue.OXYGEN, 5f))
    }

    @Test
    fun `the other air values say what they do`() {
        assertEquals(AirNote.NO_PLANTS, airNote(AirValue.CARBON_DIOXIDE, 0.4f))
        assertEquals(AirNote.PLANTS, airNote(AirValue.CARBON_DIOXIDE, 5f))
        assertEquals(AirNote.GREENHOUSE, airNote(AirValue.CARBON_DIOXIDE, 5.1f))
        assertEquals(AirNote.CLEAN, airNote(AirValue.POISON, 0f))
        assertEquals(AirNote.POISONED, airNote(AirValue.POISON, 0.1f))
        assertEquals(AirNote.FREEZING, airNote(AirValue.WARMTH, 4.2f))
        assertEquals(AirNote.WARM, airNote(AirValue.WARMTH, 6.5f))
        assertEquals(AirNote.NO_RAIN, airNote(AirValue.RAIN, 0f))
        assertEquals(AirNote.DRY, airNote(AirValue.RAIN, 4f))
        assertEquals(AirNote.FLOODS, airNote(AirValue.RAIN, 5f))
    }

    @Test
    fun `display degrees follow the spec`() {
        assertEquals(16, celsius(6.5f))
        assertEquals(-30, celsius(0f))
    }

    @Test
    fun `an air slider changes only its own value`() {
        val patch = AirValue.RAIN.patch(3f)
        assertEquals(3f, patch.rain)
        assertNull(patch.oxygen)
        assertNull(patch.warmth)
    }

    @Test
    fun `a material draft keeps every value`() {
        val material = Material(3, "Clay", 0xFFB5714A.toInt(), 3f, 0f, 4f, 0f, 0f, FloatArray(12).also { it[2] = 1f })
        val back = draftOf(material).build()!!
        assertEquals(listOf(3, "Clay", material.colour), listOf(back.id, back.name, back.colour))
        assertEquals(listOf(3f, 0f, 4f, 0f, 0f), listOf(back.hardness, back.edge, back.fertility, back.poison, back.fuel))
        assertArrayEquals(material.deposits, back.deposits)
    }

    @Test
    fun `a colour is six hex digits`() {
        assertEquals(0xFFB5714A.toInt(), parseColour("#B5714A"))
        assertEquals(0xFF00000A.toInt(), parseColour("00000a"))
        assertNull(parseColour("#12345"))
        assertNull(parseColour("-12345"))
        assertEquals("#B5714A", colourText(0xFFB5714A.toInt()))
        assertNull(draftOf(null as Material?).copy(colour = "x").build())
    }

    @Test
    fun `a new material and new species have id -1`() {
        assertEquals(-1, draftOf(null as Material?).build()!!.id)
        assertEquals(-1, draftOf(null as PlantSpecies?).build()!!.id)
        assertEquals(-1, draftOf(null as AnimalSpecies?).build()!!.id)
    }

    @Test
    fun `species drafts keep every value`() {
        val plant = PlantSpecies(2, "Flax", -1, 0.18f, 1f, 9f, 3f, 0f, Habitat.SHORE, floatArrayOf(4f, 8f, 3f, 2f, 3f), alive = true)
        val p = draftOf(plant).build()!!
        assertEquals(listOf(0.18f, 1f, 9f, 3f, 0f), listOf(p.growth, p.woody, p.fibre, p.edible, p.sap))
        assertEquals(Habitat.SHORE to true, p.habitat to p.alive)
        assertArrayEquals(plant.tolerance, p.tolerance)

        val animal = AnimalSpecies(
            8, "Wolf", -1, intArrayOf(), intArrayOf(0, 1), 4f, 3f, 8, 4, 63, 600, 4015, Habitat.LAND, false, 0.03f,
            floatArrayOf(1f, 8f, 3f, 3f, 3f), alive = true,
        )
        val a = draftOf(animal).build()!!
        assertArrayEquals(intArrayOf(0, 1), a.eatsAnimals)
        assertEquals(listOf(4, 63, 600, 4015), listOf(a.litter, a.gestationDays, a.matureDays, a.lifespanDays))
        assertEquals(listOf(4f, 3f, 0.03f), listOf(a.size, a.temper, a.capShare))
        assertEquals(8, a.speed)
        assertEquals(true, a.alive)
    }
}
