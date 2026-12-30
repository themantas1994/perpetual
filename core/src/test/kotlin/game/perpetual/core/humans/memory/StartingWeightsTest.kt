package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.humans.bondedDeathFeeling
import game.perpetual.core.humans.bondedDeathWeight
import game.perpetual.core.humans.memoryStart
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The starting weight and feeling of each memory kind, row by row from 4.15. */
class StartingWeightsTest {
    private fun weightAndFeeling(kind: EventKind): Pair<Float, Int>? = memoryStart(kind)?.let { it.weight to it.feeling }

    @Test
    fun `each kind of 4 point 15 has its starting weight and feeling`() {
        assertEquals(90f to 80, weightAndFeeling(EventKind.BIRTH))
        assertEquals(30f to -20, weightAndFeeling(EventKind.DEATH))
        assertEquals(100f to 0, weightAndFeeling(EventKind.REBIRTH))
        assertEquals(50f to -40, weightAndFeeling(EventKind.INJURY))
        assertEquals(95f to 70, weightAndFeeling(EventKind.DISCOVERY))
        assertEquals(25f to 10, weightAndFeeling(EventKind.LESSON))
        assertEquals(90f to 60, weightAndFeeling(EventKind.GIFT))
        assertEquals(35f to 20, weightAndFeeling(EventKind.FIRST_SIGHT))
        assertEquals(30f to 10, weightAndFeeling(EventKind.JOURNEY))
        assertEquals(70f to -60, weightAndFeeling(EventKind.DISASTER))
        assertEquals(40f to -30, weightAndFeeling(EventKind.RECORD_LOST))
        assertEquals(40f to -30, weightAndFeeling(EventKind.KNOWLEDGE_LOST))
        assertEquals(70f to 60, weightAndFeeling(EventKind.PARTNERED))
    }

    @Test
    fun `kinds that 4 point 15 does not list make no memory`() {
        for (kind in listOf(
            EventKind.KNOWLEDGE_DORMANT,
            EventKind.SETTLEMENT_FOUNDED,
            EventKind.SETTLEMENT_ENDED,
            EventKind.EPIDEMIC,
            EventKind.EXTINCTION,
            EventKind.WORLD_EMPTY,
        )) {
            assertNull(memoryStart(kind), kind.name)
        }
    }

    @Test
    fun `the bonded and witnessed deaths use the formulas of 4 point 15`() {
        // Bonded: weight 50 + bond / 2, feeling -bond. Witnessed: 30 and -20.
        assertEquals(50f, bondedDeathWeight(0f))
        assertEquals(80f, bondedDeathWeight(60f))
        assertEquals(40f, bondedDeathWeight(-20f))
        assertEquals(0f, bondedDeathWeight(-100f))
        assertEquals(100f, bondedDeathWeight(100f))
        assertEquals(60.toByte(), bondedDeathFeeling(-60f))
        assertEquals((-20).toByte(), bondedDeathFeeling(20f))
    }
}
