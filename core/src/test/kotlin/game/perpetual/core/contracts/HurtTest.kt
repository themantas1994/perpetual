package game.perpetual.core.contracts

import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HurtTest {
    private val state = makeState()
    private val humans = state.humans
    private val slot = humans.slotOf(state.makeHuman().also { state.makeHuman() })

    private fun harm(cause: DeathCause) = humans.harm[slot * DeathCause.entries.size + cause.ordinal]

    @Test
    fun `harm takes health and is summed for each cause`() {
        humans.hurt(slot, DeathCause.HUNGER, 3f)
        humans.hurt(slot, DeathCause.HUNGER, 3f)
        humans.hurt(slot, DeathCause.COLD, 8f)

        assertEquals(86f, humans.health[slot])
        assertEquals(6f, harm(DeathCause.HUNGER))
        assertEquals(8f, harm(DeathCause.COLD))
        assertEquals(0f, harm(DeathCause.THIRST))
        assertEquals(100f, humans.health[1 - slot])
        assertEquals(14f, humans.harm.sum())
    }

    @Test
    fun `health stops at 0 and the whole harm counts`() {
        humans.hurt(slot, DeathCause.ACCIDENT, 1000f)
        assertEquals(0f, humans.health[slot])
        assertEquals(1000f, harm(DeathCause.ACCIDENT))
        assertEquals(2, humans.count)
    }

    @Test
    fun `someone hurt by 5 or more plans again`() {
        humans.purpose[slot] = 3
        humans.hurt(slot, DeathCause.HUNGER, 4.9f)
        assertEquals(3, humans.purpose[slot])
        humans.hurt(slot, DeathCause.VIOLENCE, 5f)
        assertEquals(-1, humans.purpose[slot])
    }
}
