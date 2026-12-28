package game.perpetual.core.humans

import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NamesTest {
    private fun part(key: String): List<String> {
        val file = checkNotNull(NamesTest::class.java.getResource("/names.json")) { "names.json is not packed with :core" }.readText()
        return Json.parseToJsonElement(file).jsonObject.getValue(key).jsonArray.map { it.jsonPrimitive.content }
    }

    @Test
    fun `names json has 40 openings, 30 middles and 30 endings, each unique and in lower case`() {
        val openings = part("openings")
        val middles = part("middles")
        val endings = part("endings")
        assertEquals(40, openings.size)
        assertEquals(30, middles.size)
        assertEquals(30, endings.size)
        for (list in listOf(openings, middles, endings)) {
            assertEquals(list.size, list.toSet().size, "a syllable is listed twice")
            assertTrue(list.all { it.matches(Regex("[a-z]+")) }, "a syllable is not lower-case letters: $list")
        }
    }

    /** A name is an opening with an ending, or an opening, a middle and an ending. */
    @Test
    fun `a made name is two or three syllables from the lists, with a capital letter`() {
        val openings = part("openings")
        val middles = part("middles")
        val endings = part("endings")
        val rng = createRng(seed = 21, stream = Stream.NAMES)
        val names = HashSet<String>()
        repeat(1_000) {
            val name = makeName(rng, { false }, null)
            names.add(name)
            assertTrue(name[0].isUpperCase(), "not capitalised: $name")
            val lower = name.lowercase()
            val fits = openings.any { opening ->
                lower.startsWith(opening) && lower.removePrefix(opening).let { rest ->
                    rest in endings || middles.any { middle -> rest.startsWith(middle) && rest.removePrefix(middle) in endings }
                }
            }
            assertTrue(fits, "$name is not made from the lists")
        }
        assertTrue(names.size > 900, "only ${names.size} different names in 1,000 draws")
    }

    @Test
    fun `a name in use gets the parent's name, then a number`() {
        val first = makeName(createRng(seed = 3, stream = Stream.NAMES), { false }, null)
        val taken = mutableSetOf(first)
        val withParent = makeName(createRng(seed = 3, stream = Stream.NAMES), { it in taken }, "Ireka")
        assertEquals("$first of Ireka", withParent)
        taken += withParent
        val numbered = makeName(createRng(seed = 3, stream = Stream.NAMES), { it in taken }, "Ireka")
        assertEquals("$first 2", numbered)
        taken += numbered
        assertEquals("$first 3", makeName(createRng(seed = 3, stream = Stream.NAMES), { it in taken }, "Ireka"))
    }

    @Test
    fun `without a parent, a name in use gets only a number`() {
        val first = makeName(createRng(seed = 4, stream = Stream.NAMES), { false }, null)
        val taken = setOf(first)
        assertEquals("$first 2", makeName(createRng(seed = 4, stream = Stream.NAMES), { it in taken }, null))
    }

    /** T-HUM-2, names: 10,000 people, no two with an equal living name. */
    @Test
    fun `10,000 people have no two equal living names`() {
        val rng = createRng(seed = 31, stream = Stream.NAMES)
        val living = HashSet<String>()
        var parent: String? = null
        repeat(10_000) {
            val name = makeName(rng, { it in living }, parent)
            assertTrue(living.add(name), "$name is given twice")
            parent = name
        }
        assertEquals(10_000, living.size)
    }
}
