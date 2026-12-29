package game.perpetual.app.screens.speed

import game.perpetual.app.session.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

private const val MILLI = 1_000_000L

class SpeedResultTest {
    private class TestClock : Clock {
        var now = 0L

        override fun nanos() = now

        override fun millis() = 0L
    }

    private val clock = TestClock()

    @Test
    fun `the figure is the mean of the measured ticks, without the warm-up`() = runTest {
        var ticks = 0
        // 100 ms a tick to warm up; then 10 ms, and every tenth 60 ms: 15 ms on average
        val result = timeTicks(clock, warmUp = 1_000 * MILLI, measure = 3_000 * MILLI, step = {
            clock.now += if (ticks < 10) {
                100 * MILLI
            } else if (ticks % 10 == 9) {
                60 * MILLI
            } else {
                10 * MILLI
            }
            ticks++
        })
        assertEquals(200, result.ticks)
        assertEquals(1000 / 15f, result.ticksPerSecond, 0.01f)
        assertEquals(60 * MILLI, result.slowestNanos)
        assertTrue(result.passed)
    }

    @Test
    fun `59 ticks a second do not pass the gate and 60 do`() {
        assertFalse(SpeedResult(590, 10_000 * MILLI, 0).passed)
        assertTrue(SpeedResult(600, 10_000 * MILLI, 0).passed)
    }

    @Test
    fun `the figure that is shown never says 60 for a run that did not pass`() {
        assertEquals("59.6", SpeedResult(596, 10_000 * MILLI, 0).shown(Locale.ROOT))
        assertEquals("59.9", SpeedResult(59_999, 1_000_000 * MILLI, 0).shown(Locale.ROOT))
        assertEquals("60.0", SpeedResult(600, 10_000 * MILLI, 0).shown(Locale.ROOT))
        assertEquals("1,234.5", SpeedResult(12_345, 10_000 * MILLI, 0).shown(Locale.ROOT))
    }

    @Test
    fun `it tells how far it is`() = runTest {
        val seen = ArrayList<Float>()
        timeTicks(clock, 1_000 * MILLI, 3_000 * MILLI, { clock.now += 50 * MILLI }, { seen += it })
        assertEquals(seen.sorted(), seen)
        assertTrue(seen.first() < 0.15f && seen.last() > 0.9f, "$seen")
        assertTrue(seen.size in 10..20, "${seen.size}")
    }

    @Test
    fun `it ends when it is cancelled`() = runTest {
        var ticks = 0
        coroutineScope {
            lateinit var stop: () -> Unit
            val run = async(start = CoroutineStart.LAZY) {
                timeTicks(clock, 0, Long.MAX_VALUE, {
                    clock.now += MILLI
                    if (++ticks == 5) stop()
                })
            }
            stop = { run.cancel(CancellationException("enough")) }
            run.join()
        }
        assertEquals(5, ticks)
    }
}
