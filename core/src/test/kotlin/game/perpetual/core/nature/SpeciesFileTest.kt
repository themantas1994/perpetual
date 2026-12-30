package game.perpetual.core.nature

import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Tol
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SpeciesFileTest {
    private val s = makeState { addDefaultSpecies(this) }

    @Test
    fun `the thirteen plants are those of spec 3-3, with sap trees from warmth 7`() {
        val rows = s.plantSpecies.map { p ->
            listOf(p.growth, p.woody, p.fibre, p.edible, p.sap, p.tolerance[0], p.tolerance[1], p.tolerance[3])
        }
        val table = listOf(
            listOf(0.25f, 0f, 3f, 1f, 0f, 3f, 9f, 3f),
            listOf(0.22f, 0f, 2f, 8f, 0f, 5f, 8.5f, 2f),
            listOf(0.20f, 0f, 1f, 7f, 0f, 4.5f, 8.5f, 2f),
            listOf(0.12f, 3f, 1f, 6f, 0f, 3f, 8f, 3f),
            listOf(0.12f, 0f, 0f, 8f, 0f, 6f, 10f, 3f),
            listOf(0.04f, 9f, 2f, 3f, 1f, 4f, 8f, 4f),
            listOf(0.04f, 9f, 2f, 1f, 1f, 1.5f, 6.5f, 4f),
            listOf(0.05f, 7f, 6f, 6f, 0f, 7f, 10f, 3f),
            listOf(0.04f, 8f, 1f, 0f, 8f, 7f, 10f, 3f),
            listOf(0.18f, 1f, 9f, 3f, 0f, 4f, 8f, 2f),
            listOf(0.20f, 2f, 8f, 1f, 0f, 3f, 9.5f, 4f),
            listOf(0.06f, 6f, 3f, 1f, 0f, 5f, 10f, 5f),
            listOf(0.25f, 0f, 2f, 2f, 0f, 2f, 9.5f, 3f),
        )
        assertEquals(table, rows)
        assertEquals(List(13) { it }, s.plantSpecies.map { it.id })
        assertEquals(
            mapOf(10 to Habitat.SHORE, 12 to Habitat.WATER),
            s.plantSpecies.filter { it.habitat != Habitat.LAND }.associate {
                it.id to
                    it.habitat
            },
        )
    }

    @Test
    fun `the fourteen animals are those of spec 3-4, as tuned for survival`() {
        val rows = s.animalSpecies.map { a ->
            listOf(a.size, a.temper, a.speed, a.litter, a.gestationDays, a.matureDays, a.lifespanDays / 365) + a.tolerance.take(3)
        }
        val table = listOf(
            listOf(5f, 5f, 6, 2, 200, 500, 14, 2f, 9f, 3f),
            listOf(4f, 3f, 5, 2, 150, 400, 14, 2f, 9f, 2.5f),
            listOf(8f, 3f, 4, 1, 280, 700, 18, 2f, 9f, 3f),
            listOf(7f, 3f, 9, 1, 335, 900, 24, 2f, 8.5f, 3f),
            listOf(5f, 6f, 4, 5, 115, 300, 12, 3f, 9f, 3f),
            listOf(1f, 4f, 4, 5, 31, 130, 6, 2f, 8.5f, 3f),
            listOf(1f, 3f, 8, 6, 28, 180, 7, 2f, 9.5f, 3f),
            listOf(0.5f, 6f, 2, 6, 22, 60, 2, 3f, 10f, 2.5f),
            listOf(4f, 3f, 8, 4, 63, 600, 11, 1f, 8f, 3f),
            listOf(6f, 9f, 7, 5, 110, 1000, 14, 4f, 10f, 3f),
            listOf(7f, 8f, 5, 2, 220, 1500, 24, 1f, 8.5f, 3f),
            listOf(1f, 5f, 3, 8, 10, 200, 4, 1.5f, 9.5f, 2f),
            listOf(4f, 5f, 5, 4, 20, 700, 10, 1.5f, 9f, 2.5f),
            listOf(1f, 1f, 0, 6, 15, 300, 6, 1f, 9f, 1.5f),
        )
        assertEquals(table, rows)
        val shares = listOf(12, 10, 8, 6, 7, 13, 10, 8, 3, 2, 1, 14, 4, 2)
        assertEquals(shares, s.animalSpecies.map { Math.round(it.capShare * 100) })
        assertEquals(listOf(11, 12, 13), s.animalSpecies.filter { it.habitat == Habitat.WATER }.map { it.id })
        assertEquals(listOf(6), s.animalSpecies.filter { it.flies }.map { it.id })
        assertEquals(List(14) { if (it == 13) 2f else 3f }, s.animalSpecies.map { it.tolerance[Tol.POISON_MAX.ordinal] })
        assertEquals(List(14) { if (it >= 11) 10f else 3f }, s.animalSpecies.map { it.tolerance[Tol.SALT_MAX.ordinal] })
        assertTrue(s.animalSpecies.none { it.alive } && s.plantSpecies.none { it.alive })
    }

    /**
     * Six diets differ from the first table of spec 3.4. Bears do not hunt deer, which otherwise die out within twenty years. Large fish
     * also eat water weed: small fish starve by the thousand now and then, and pure hunters do not outlast that. Four are wider: deer also eat conifers, cattle flax and reed, horses flax and scrub, and rabbits
     * flax. With the table's diets nobody eats those plants, they take the room of the rest, and the grazers starve within years.
     */
    @Test
    fun `each eats what the table says`() {
        val plants = mapOf(
            0 to listOf(0, 3, 5, 6), 1 to listOf(0, 3, 11), 2 to listOf(0, 1, 9, 10), 3 to listOf(0, 9, 11), 4 to listOf(3, 4, 5),
            5 to listOf(0, 2, 9),
            6 to listOf(0, 1, 2), 7 to listOf(1, 4), 10 to listOf(3), 11 to listOf(12), 12 to listOf(12), 13 to listOf(12),
        )
        val animals = mapOf(8 to listOf(0, 1, 4, 5), 9 to listOf(0, 2, 3, 4), 10 to listOf(11, 12), 12 to listOf(11))
        for (a in s.animalSpecies) {
            assertArrayEquals((plants[a.id] ?: emptyList()).toIntArray(), a.eatsPlants.sortedArray(), a.name)
            assertArrayEquals((animals[a.id] ?: emptyList()).toIntArray(), a.eatsAnimals.sortedArray(), a.name)
        }
    }

    @Test
    fun `every world gets species of its own`() {
        val other = makeState { addDefaultSpecies(this) }
        assertNotSame(s.animalSpecies[0], other.animalSpecies[0])
        assertNotSame(s.animalSpecies[0].tolerance, other.animalSpecies[0].tolerance)
        assertEquals(s.animalSpecies.size, s.animalSpecies.map { it.name }.toSet().size)
    }
}
