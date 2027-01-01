package game.perpetual.core.perpetual

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.humans.person
import game.perpetual.core.humans.slot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Giving and taking away the status (spec 7.5), and T-PER-3. */
class StatusTest {
    @Test
    fun `T-PER-3 a Perpetual aged 300 lives when nothing else kills them`() {
        val town = Town()
        val s = town.s
        val old = s.person(age = 300)
        town.perpetual(old)
        val ordinary = s.person(age = 300)

        town.days(365)

        assertTrue(s.humans.slotOf(old) >= 0)
        assertEquals(-1, s.humans.slotOf(ordinary))
    }

    @Test
    fun `giving the status makes a new soul that holds nothing yet, sized as a person is`() {
        val town = Town()
        val s = town.s
        val id = s.person()
        val name = s.humans.name[s.slot(id)]
        val next = s.nextId

        val soul = town.perpetual(id)

        assertEquals(next, soul.id)
        assertEquals(next + 1, s.nextId)
        assertEquals(name, soul.firstName)
        assertEquals(-1, soul.waitingSince)
        assertTrue(soul.memories.isEmpty())
        assertTrue(soul.pastLives.isEmpty())
        assertEquals(6, soul.known.size)
        assertEquals(s.tree.nodes.size, soul.skill.size)
        assertEquals(18, soul.bestSeen.size)
        assertEquals(18, soul.bestHandled.size)
        assertEquals(10, soul.experience.size)
        assertEquals(11 + s.tree.actions.size, soul.did.size)
        assertTrue(s.soulQueue.isEmpty())
    }

    @Test
    fun `giving it twice, or taking it from someone ordinary, changes nothing`() {
        val town = Town()
        val s = town.s
        val perpetual = s.person()
        town.perpetual(perpetual)
        val ordinary = s.person()
        val next = s.nextId

        setPerpetual(s, perpetual, true, town.ctx)
        setPerpetual(s, ordinary, false, town.ctx)
        setPerpetual(s, 9_999, true, town.ctx)

        assertEquals(1, s.souls.size)
        assertEquals(next, s.nextId)
    }

    @Test
    fun `T-PER-1 status given to an ordinary person makes a soul with their current mind`() {
        val town = Town()
        val s = town.s
        val id = s.person()
        s.minds.getValue(id).memories += memory(0, 5, 10)
        s.humans.known[s.slot(id) * 6] = 1L
        val soul = town.perpetual(id)

        town.die(id)

        assertEquals(1, soul.memories.size)
        assertEquals(1L, soul.known[0])
    }

    @Test
    fun `T-PER-1 removing the status deletes the soul and leaves the person their nodes and memories`() {
        val town = Town()
        val s = town.s
        val id = s.person()
        val soul = town.perpetual(id)
        s.minds.getValue(id).memories += memory(0, 5, 10)
        s.humans.known[s.slot(id) * 6] = 1L
        val age = s.humans.maxAgeYears[s.slot(id)]

        setPerpetual(s, id, false, town.ctx)

        assertEquals(-1, s.humans.soul[s.slot(id)])
        assertTrue(s.souls.none { it.id == soul.id })
        assertEquals(1L, s.humans.known[s.slot(id) * 6])
        assertEquals(1, s.minds.getValue(id).memories.size)
        assertEquals(age, s.humans.maxAgeYears[s.slot(id)], "under the maximum age, nothing changes")
    }

    @Test
    fun `T-PER-1 over the maximum age, removing the status gives 1 day to 5 years more`() {
        var least = Float.MAX_VALUE
        var most = 0f
        for (seed in 1L..400L) {
            val town = Town(seed = seed)
            val s = town.s
            val id = s.person(age = 122)
            town.perpetual(id)
            s.humans.maxAgeYears[s.slot(id)] = 110f

            setPerpetual(s, id, false, town.ctx)

            val more = (s.humans.maxAgeYears[s.slot(id)] - 122f) * 365
            least = minOf(least, more)
            most = maxOf(most, more)
            town.day()
            assertTrue(s.humans.slotOf(id) >= 0 || more < 1.5f, "not on the day itself")
        }
        assertTrue(least >= 0.99f) { "$least days" }
        assertTrue(most <= 5 * 365 + 0.01f) { "$most days" }
        assertTrue(least < 60 && most > 4 * 365) { "$least to $most days" }
    }

    @Test
    fun `T-PER-1 at exactly the maximum age, removing the status gives more time`() {
        val town = Town()
        val s = town.s
        val id = s.person(age = 100)
        town.perpetual(id)
        s.humans.maxAgeYears[s.slot(id)] = 100f

        setPerpetual(s, id, false, town.ctx)

        assertTrue(s.humans.maxAgeYears[s.slot(id)] > 100f)
    }

    @Test
    fun `T-PER-1 the new maximum age is capped at 132`() {
        for (seed in 1L..40L) {
            val town = Town(seed = seed)
            val s = town.s
            val id = s.person(age = 131)
            town.perpetual(id)

            setPerpetual(s, id, false, town.ctx)

            val max = s.humans.maxAgeYears[s.slot(id)]
            assertTrue(max > 131f && max <= 132f) { "$max" }
        }
    }

    @Test
    fun `T-PER-1 over 132, a person who loses the status dies of age that day`() {
        val town = Town()
        val s = town.s
        val id = s.person(age = 200)
        town.perpetual(id)

        setPerpetual(s, id, false, town.ctx)
        town.day()

        assertEquals(-1, s.humans.slotOf(id))
        assertEquals(DeathCause.AGE.name, town.events.single { it.kind == EventKind.DEATH }.tag)
        assertTrue(s.souls.isEmpty())
    }
}
