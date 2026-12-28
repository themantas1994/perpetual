package game.perpetual.app.session

private const val NANOS = 1_000_000_000L

/** Says when the next tick is due. A loop that falls behind does not try to catch up (spec 9.4). */
class Pacer {
    private var rate = 0f
    private var interval = 0L
    private var next = 0L

    /** Ticks a second: 0 stands still, infinity is as fast as it goes. */
    fun setRate(ticksPerSecond: Float, now: Long) {
        if (ticksPerSecond == rate) return
        val standing = rate <= 0f
        rate = ticksPerSecond
        interval = if (rate > 0f && rate.isFinite()) (NANOS / rate.toDouble()).toLong() else 0L
        // From a stand the first tick comes at once; a faster pace does not wait out the slower one
        next = if (standing) now else minOf(next, now + interval)
    }

    fun due(now: Long): Boolean = rate > 0f && now >= next

    fun ticked(now: Long) {
        next = if (next + interval <= now) now + interval else next + interval
    }

    /** Nanoseconds until a tick is due, [Long.MAX_VALUE] if none will be. */
    fun wait(now: Long): Long = if (rate > 0f) maxOf(0L, next - now) else Long.MAX_VALUE
}

/** The ticks a second that really happen, counted over about a second. */
class RateMeter {
    private var start = 0L
    private var count = 0

    var rate: Float = 0f
        private set

    /** A new pace begins: until it is measured, [rate] is the one that was asked for, or 0 if there is no limit. */
    fun restart(expected: Float, now: Long) {
        rate = if (expected.isFinite()) expected else 0f
        start = now
        count = 0
    }

    fun tick(now: Long) {
        count++
        val passed = now - start
        if (passed < NANOS) return
        rate = count * NANOS.toFloat() / passed
        start = now
        count = 0
    }
}
