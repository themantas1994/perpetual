package game.perpetual.app.session

import game.perpetual.app.settings.Settings

/** What the phone says about its heat. [AndroidHeatSensor] asks Android. */
interface HeatSensor : AutoCloseable {
    /** `PowerManager`'s thermal status: 0 none, 1 light, 2 moderate, 3 severe, and hotter above that. */
    val status: Int
    val batterySaver: Boolean

    /** The thermal headroom in 10 seconds, or NaN if the phone cannot say. */
    fun headroom(): Float

    override fun close() = Unit
}

/** The table of spec 9.9. Feed it with [update]; it asks for the headroom no more than once every 10 seconds. */
class HeatRules(private val sensor: HeatSensor) {
    var heat: Heat = Heat.NONE
        private set

    private var batterySaver = false
    private var headroom = Float.NaN
    private var headroomAt = 0L
    private var asked = false
    private var supported = true

    /** Since when the readings have all been below [heat], and the hottest of them. */
    private var coolSince: Long? = null
    private var coolest = Heat.NONE

    fun update(now: Long) {
        batterySaver = sensor.batterySaver
        val reading = maxOf(ofStatus(sensor.status), ofHeadroom(askHeadroom(now)))
        if (reading >= heat) {
            heat = reading
            coolSince = null
            return
        }
        val since = coolSince
        if (since == null) {
            coolSince = now
            coolest = reading
            return
        }
        coolest = maxOf(coolest, reading)
        if (now - since >= RECOVERY) {
            heat = coolest
            coolSince = null
        }
    }

    /** Frames and snapshots a second. */
    fun frameCap(settings: Settings): Int {
        val capped = settings.heatLimits && (heat >= Heat.LIGHT || batterySaver)
        return if (capped) minOf(CAPPED_FRAMES, settings.frameCap) else settings.frameCap
    }

    /** Ticks a second. The cap of [Heat.SEVERE] cannot be turned off. */
    fun tickCap(settings: Settings): Float = when {
        heat == Heat.SEVERE -> SEVERE_TICKS
        heat == Heat.MODERATE && settings.heatLimits -> MODERATE_TICKS
        else -> Float.POSITIVE_INFINITY
    }

    private fun askHeadroom(now: Long): Float {
        if (!supported || (asked && now - headroomAt < HEADROOM_EVERY)) return headroom
        headroom = sensor.headroom()
        headroomAt = now
        // NaN or 0 the first time means that the phone has no headroom to give
        if (!asked && (headroom.isNaN() || headroom == 0f)) supported = false
        asked = true
        return headroom
    }

    private fun ofStatus(status: Int): Heat = Heat.entries[status.coerceIn(0, Heat.SEVERE.ordinal)]

    private fun ofHeadroom(value: Float): Heat = when {
        value >= 1.0f -> Heat.SEVERE
        value >= 0.9f -> Heat.MODERATE
        value >= 0.8f -> Heat.LIGHT
        else -> Heat.NONE // NaN too
    }

    private companion object {
        const val RECOVERY = 60_000_000_000L
        const val HEADROOM_EVERY = 10_000_000_000L
        const val CAPPED_FRAMES = 30
        const val MODERATE_TICKS = 15f
        const val SEVERE_TICKS = 3f
    }
}
