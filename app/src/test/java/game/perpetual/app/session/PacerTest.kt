package game.perpetual.app.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Ticks run against a clock, and a loop that falls behind does not catch up (spec 9.4). */
class PacerTest {
    private val pacer = Pacer()

    /** Looks every millisecond from [from] for [millis] and ticks when a tick is due. */
    private fun ticks(from: Long, millis: Int): Int {
        var count = 0
        for (i in 0 until millis) {
            val now = from + i * MILLI
            if (pacer.due(now)) {
                pacer.ticked(now)
                count++
            }
        }
        return count
    }

    @Test
    fun `it keeps the rate`() {
        for (rate in listOf(1f, 3f, 7f, 15f, 30f)) {
            pacer.setRate(0f, 0)
            pacer.setRate(rate, 0)
            assertEquals((rate * 10).toInt(), ticks(0, 10_000), "rate $rate")
        }
    }

    @Test
    fun `nothing is due while paused`() {
        assertFalse(pacer.due(0))
        assertEquals(Long.MAX_VALUE, pacer.wait(0))
        pacer.setRate(30f, 0)
        pacer.setRate(0f, 0)
        assertEquals(0, ticks(0, 1000))
    }

    @Test
    fun `with no limit a tick is always due`() {
        pacer.setRate(Float.POSITIVE_INFINITY, 0)
        assertEquals(1000, ticks(0, 1000))
        assertEquals(0, pacer.wait(1000 * MILLI))
    }

    @Test
    fun `the first tick comes at once and then it waits`() {
        pacer.setRate(1f, 5 * MILLI)
        assertTrue(pacer.due(5 * MILLI))
        pacer.ticked(5 * MILLI)
        assertEquals(1000 * MILLI, pacer.wait(5 * MILLI))
        assertEquals(400 * MILLI, pacer.wait(605 * MILLI))
    }

    @Test
    fun `a slow tick is not made up for`() {
        pacer.setRate(10f, 0)
        pacer.ticked(0)
        // Two seconds pass, so 20 ticks were missed: one comes now and the next a tenth of a second later
        val late = 2000 * MILLI
        assertTrue(pacer.due(late))
        pacer.ticked(late)
        assertFalse(pacer.due(late + 99 * MILLI))
        assertTrue(pacer.due(late + 100 * MILLI))
    }

    @Test
    fun `a faster rate does not wait out the slower one`() {
        pacer.setRate(1f, 0)
        pacer.ticked(0)
        pacer.setRate(10f, 0)
        assertEquals(100 * MILLI, pacer.wait(0))
    }

    @Test
    fun `setting the same rate again brings no tick forward`() {
        pacer.setRate(1f, 0)
        pacer.ticked(0)
        pacer.setRate(1f, 500 * MILLI)
        assertEquals(500 * MILLI, pacer.wait(500 * MILLI))
    }

    @Test
    fun `the real rate is counted over about a second`() {
        val meter = RateMeter()
        meter.restart(30f, 0)
        assertEquals(30f, meter.rate)
        var now = 0L
        repeat(36) {
            now += 55 * MILLI
            meter.tick(now)
        }
        assertEquals(1000f / 55f, meter.rate, 0.1f)
        meter.restart(Float.POSITIVE_INFINITY, now)
        assertEquals(0f, meter.rate)
        repeat(2) {
            now += 1000 * MILLI
            meter.tick(now)
        }
        assertEquals(1f, meter.rate, 0.01f)
    }

    private companion object {
        const val MILLI = 1_000_000L
    }
}
