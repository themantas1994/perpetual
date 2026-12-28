package game.perpetual.app.screens.speed

import game.perpetual.app.session.Clock
import game.perpetual.core.engine.SpeedGate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale
import kotlin.math.floor

private const val NANOS = 1e9
private const val TELL_EVERY = 250_000_000L

/** [ticks] ticks took [nanos] nanoseconds, the longest of them [slowestNanos]. */
class SpeedResult(val ticks: Int, val nanos: Long, val slowestNanos: Long) {
    /** The mean, which is what the gate is judged by (spec 12.5). */
    val ticksPerSecond: Float get() = (ticks * NANOS / nanos).toFloat()
    val passed: Boolean get() = ticksPerSecond >= SpeedGate.NEEDED_TICKS_PER_SECOND

    /** The mean with one decimal, rounded down: a run just below the gate must not look as if it had reached it. */
    fun shown(locale: Locale): String = String.format(locale, "%,.1f", floor(ticks * NANOS / nanos * 10) / 10)
}

/**
 * Runs [step] for [warmUp] nanoseconds, in which the phone compiles the code and raises its clock, and then times it for
 * [measure] nanoseconds. [onProgress] gets 0 to 1, a few times a second.
 */
suspend fun timeTicks(clock: Clock, warmUp: Long, measure: Long, step: () -> Unit, onProgress: (Float) -> Unit = {}): SpeedResult {
    val job = currentCoroutineContext()
    val begin = clock.nanos()
    var told = begin
    var from = begin
    var now = begin
    var ticks = 0
    var slowest = 0L
    var warm = warmUp <= 0
    while (!warm || now - from < measure) {
        job.ensureActive()
        step()
        val end = clock.nanos()
        if (warm) {
            ticks++
            slowest = maxOf(slowest, end - now)
        } else if (end - begin >= warmUp) {
            warm = true
            from = end
        }
        now = end
        if (now - told >= TELL_EVERY) {
            told = now
            onProgress(((now - begin).toFloat() / (warmUp + measure)).coerceAtMost(1f))
        }
    }
    return SpeedResult(ticks, now - from, slowest)
}
