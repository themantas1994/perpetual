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

    /**
     * Fragments that must not appear in any name made from the lists, checked against every combination. They cover slurs,
     * crude words, words that spell out a word in the lists' joins, diseases and well-known fictional names.
     */
    private val unfortunate = listOf(
        "shit", "fuck", "cunt", "cock", "dick", "pussy", "bitch", "whore", "slut", "nigg", "fag", "kike", "spic", "chink",
        "wop", "jew", "rape", "retard", "twat", "bastard", "dyke", "tit", "cum", "anal", "sho", "nazi", "hitler", "abo",
        "boob", "moron", "drool", "mordor", "pimp", "noob", "homo", "loon", "tool", "hiv", "sex", "porn", "piss", "turd",
        "crap", "dong", "butt", "fart", "poop", "bum", "anus", "tits", "pox", "plague", "polio", "cholera", "rabies",
        "leprosy", "lepra", "malaria", "scurvy", "measles", "mumps", "typhus", "tetanus", "herpes", "syphilis", "ebola",
        "smallpox", "gout", "gandalf", "frodo", "bilbo", "sauron", "gollum", "gondor", "aragorn", "legolas", "elrond",
        "arwen", "gimli", "voldemort", "hermione", "dumbledore", "snape", "hogwarts", "dracula", "batman", "superman",
        "spock", "klingon", "vulcan", "tatooine", "pikachu", "mario", "zelda", "shire", "hobbit", "tolkien", "potter",
        "hagrid", "nazgul", "skywalker", "kenobi", "chewbacca", "tardis", "dalek", "cyberman", "sephiroth", "bowser",
        "goku", "naruto", "kirby", "sonic", "luigi", "kirk", "picard",
        "vulv", "vulgar", "bimbo", "kafir", "abbo",
    )

    /** Short fictional and mythological names, which must not be a whole name (a fragment would catch too many ordinary names). */
    private val wholeNames = listOf(
        "ron", "luke", "leia", "yoda", "vader", "harry", "frodo", "link", "hermes", "zeus", "thor", "loki", "odin", "ares", "ra",
    )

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

    /** Spec 4.1: a name is 2 to 3 syllables, so every part is exactly one: at most two consonants, one vowel, at most two consonants. */
    @Test
    fun `every part in names json is one syllable`() {
        val one = Regex("[^aeiou]{0,2}[aeiou][^aeiou]{0,2}")
        for (key in listOf("openings", "middles", "endings")) {
            for (syllable in part(key)) assertTrue(syllable.matches(one), "$key has $syllable, which is not one syllable")
        }
    }

    /** Every name the lists can make (2-part and 3-part), checked against the fragments above. */
    @Test
    fun `no name the lists can make is crude, a fictional name or has doubled vowels`() {
        val openings = part("openings")
        val middles = part("middles")
        val endings = part("endings")
        val bad = ArrayList<String>()
        var checked = 0
        for (o in openings) {
            for (e in endings) {
                if (isBad(o + e)) bad.add(o + e)
                checked++
                for (m in middles) {
                    if (isBad(o + m + e)) bad.add(o + m + e)
                    checked++
                }
            }
        }
        assertEquals(40 * 30 + 40 * 30 * 30, checked)
        assertEquals(emptyList<String>(), bad, "names that are crude, fictional, or have doubled vowels")
    }

    /** A name is bad if it has an unfortunate fragment, is a short fictional name, or has two vowels in a row (such as "Falriir"). */
    private fun isBad(name: String): Boolean {
        val lower = name.lowercase()
        return unfortunate.any { lower.contains(it) } || lower in wholeNames || Regex("[aeiou]{2}").containsMatchIn(lower)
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

    /** Spec 4.1 says "a parent's name": only the parent's own first name, without " of ..." and without a number. */
    @Test
    fun `the parent's name in a child's name is only the parent's first name`() {
        val first = makeName(createRng(seed = 41, stream = Stream.NAMES), { false }, null)
        val taken = setOf(first)
        assertEquals(
            "$first of Ithbador",
            makeName(createRng(seed = 41, stream = Stream.NAMES), { it in taken }, "Ithbador of Nelara of Pima 2"),
        )
        assertEquals("$first of Tamu", makeName(createRng(seed = 41, stream = Stream.NAMES), { it in taken }, "Tamu 2"))
    }

    /** T-HUM-2, names: 10,000 people, no two with an equal living name, each named after the one before, with no chains. */
    @Test
    fun `10,000 people have no two equal living names, and no chain of parents' names`() {
        val rng = createRng(seed = 31, stream = Stream.NAMES)
        val living = HashSet<String>()
        var parent: String? = null
        repeat(10_000) {
            val name = makeName(rng, { it in living }, parent)
            assertTrue(living.add(name), "$name is given twice")
            assertTrue(name.split(" of ").size <= 2, "$name chains parents' names")
            val afterOf = name.substringAfter(" of ", "")
            assertTrue(!afterOf.contains(' '), "$name has more than a first name after 'of'")
            parent = name
        }
        assertEquals(10_000, living.size)
    }
}
