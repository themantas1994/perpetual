package game.perpetual.core.contracts

import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class SettlementTest {
    private val home = settlement(1)

    private fun settlement(id: Int) = Settlement(id, "Home $id", 0, 1, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f)

    private fun inForce(a: Aid) = home.aid[a.ordinal]

    @Test
    fun `work helps from the next day, summed or the best of it`() {
        home.raise(Aid.MACHINES, 2f)
        home.raise(Aid.MACHINES, 3f)
        home.raise(Aid.GUARD, 2f)
        home.raise(Aid.GUARD, 1f)
        assertEquals(0f, inForce(Aid.MACHINES))

        home.turnDay(tick = 10)
        assertEquals(5f, inForce(Aid.MACHINES))
        assertEquals(2f, inForce(Aid.GUARD))

        home.turnDay(tick = 11)
        assertEquals(0f, inForce(Aid.MACHINES))
        assertEquals(0f, inForce(Aid.GUARD))
    }

    @Test
    fun `help for a month holds for 30 days`() {
        home.raise(Aid.PREVENTION, 4f)
        home.turnDay(tick = 10)
        for (tick in 11..39) {
            home.turnDay(tick)
            assertEquals(4f, inForce(Aid.PREVENTION), "on day $tick")
        }
        home.turnDay(tick = 40)
        assertEquals(0f, inForce(Aid.PREVENTION))
    }

    @Test
    fun `better help replaces what is in force and starts a new month, weaker help does not`() {
        home.raise(Aid.PREVENTION, 4f)
        home.turnDay(tick = 10)
        home.raise(Aid.PREVENTION, 3f)
        home.turnDay(tick = 20)
        assertEquals(4f, inForce(Aid.PREVENTION))
        assertEquals(40, home.aidUntil[Aid.PREVENTION.ordinal])

        home.raise(Aid.PREVENTION, 6f)
        home.turnDay(tick = 30)
        assertEquals(6f, inForce(Aid.PREVENTION))
        assertEquals(60, home.aidUntil[Aid.PREVENTION.ordinal])
    }

    @Test
    fun `the same help again starts a new month`() {
        for (tick in intArrayOf(10, 20)) {
            home.raise(Aid.PREVENTION, 4f)
            home.turnDay(tick)
        }
        assertEquals(4f, inForce(Aid.PREVENTION))
        assertEquals(50, home.aidUntil[Aid.PREVENTION.ordinal])
    }

    @Test
    fun `help can start on any day`() {
        for (tick in 1..5) home.turnDay(tick)
        home.raise(Aid.SEASONS, 0.1f)
        home.turnDay(tick = 6)
        assertEquals(0.1f, inForce(Aid.SEASONS))
        assertEquals(371, home.aidUntil[Aid.SEASONS.ordinal])
    }

    @Test
    fun `a settlement is found by its id`() {
        val s = makeState()
        assertNull(s.settlement(3))
        for (id in intArrayOf(3, 8, 9, 40, 41)) s.settlements += settlement(id)
        for (found in s.settlements) assertSame(found, s.settlement(found.id))
        for (id in intArrayOf(-1, 0, 4, 10, 42)) assertNull(s.settlement(id))
    }
}
