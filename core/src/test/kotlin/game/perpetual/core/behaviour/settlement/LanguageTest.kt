package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Who speaks the language of a settlement, and from when (spec 4.16). Nobody here knows `speech`. That founders do is in FoundingTest. */
class LanguageTest {
    @Test
    fun `a child born there speaks the language at 5`() {
        val s = peopleState()
        val town = s.speakingTown()
        s.tick = 100
        val child = s.person(town.home, town) { slot ->
            age(slot, 0f, tick = 100)
            settledTick[slot] = 100
        }
        val towns = Towns(s)
        s.tick += FIVE_YEARS - 60
        towns.days(60) { assertFalse(town.language in s.languagesOf(child), "day ${s.tick}") }
        towns.days(30)
        assertArrayEquals(intArrayOf(town.language), s.languagesOf(child))

        // Once is enough
        towns.days(60)
        assertArrayEquals(intArrayOf(town.language), s.languagesOf(child))
    }

    @Test
    fun `whoever joins speaks it after 5 years there and forgets nothing`() {
        val s = peopleState()
        val town = s.speakingTown()
        val other = s.nextId++
        s.languages += Language(other, -1, 0)
        s.person(town.home, town)
        s.tick = 400
        val joins = s.person(town.home)
        s.minds.getValue(s.humans.id[joins]).languages = intArrayOf(other)
        val towns = Towns(s)
        towns.days(1)
        assertTrue(s.humans.settlement[joins] == town.id && s.humans.settledTick[joins] == 400)

        s.tick = 400 + FIVE_YEARS - 60
        towns.days(60) { assertArrayEquals(intArrayOf(other), s.languagesOf(joins), "day ${s.tick}") }
        towns.days(30)
        assertArrayEquals(intArrayOf(other, town.language), s.languagesOf(joins))
    }

    private fun SimState.speakingTown(): Settlement {
        val town = town(tile(16, 16))
        languages += Language(nextId++, -1, 0).also { town.language = it.id }
        return town
    }

    private fun SimState.languagesOf(slot: Int): IntArray = minds.getValue(humans.id[slot]).languages

    private companion object {
        const val FIVE_YEARS = 5 * Limits.DAYS_PER_YEAR
    }
}
