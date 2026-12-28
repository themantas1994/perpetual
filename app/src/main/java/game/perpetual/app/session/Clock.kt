package game.perpetual.app.session

/** The time, which the simulation itself never asks for (spec 11.1). */
interface Clock {
    /** Nanoseconds that only go forward, for the pace of the game. */
    fun nanos(): Long

    /** Milliseconds since 1970, for the time on a save. */
    fun millis(): Long
}

object DeviceClock : Clock {
    override fun nanos(): Long = System.nanoTime()

    override fun millis(): Long = System.currentTimeMillis()
}
