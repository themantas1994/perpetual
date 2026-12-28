package game.perpetual.app.map

import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.WorldStats

/** Decides when to draw: only if something changed, and never more often than the frame cap (spec 9.5 and 9.9). Times in nanoseconds. */
internal class FramePace {
    private var changed = false
    private var lastChange = LONG_AGO
    private var lastDraw = LONG_AGO
    private var blendEnds = LONG_AGO

    /** Whether to draw now. Creatures walk until [blendEnds]; they are drawn once more after it, where they arrived. */
    fun draw(now: Long, framesASecond: Int, changed: Boolean, blendEnds: Long): Boolean {
        this.blendEnds = blendEnds
        if (changed) {
            this.changed = true
            lastChange = now
        }
        if (!this.changed && lastDraw >= blendEnds) return false
        if (now - lastDraw < SECOND / maxOf(framesASecond, 1) - TOLERANCE) return false
        this.changed = false
        lastDraw = now
        return true
    }

    /** Whether to look again at the next frame of the screen. Otherwise a slower look now and then is enough. */
    fun busy(now: Long): Boolean = changed || lastDraw < blendEnds || now - lastChange < CALM

    private companion object {
        const val SECOND = 1_000_000_000L

        /** Frames of the screen do not come at exact times. */
        const val TOLERANCE = 2_000_000L
        const val CALM = 100_000_000L
        const val LONG_AGO = Long.MIN_VALUE / 2
    }
}

/** Remembers which snapshot was seen last. A snapshot is used again, so the same object can be a new picture. */
internal class Seen {
    private var any = false

    /** Only to compare it: its contents belong to the simulation (`SimSession.latest`). */
    private var snapshot: Snapshot? = null
    private var tick: Tick = 0
    private var stats: WorldStats? = null

    /** Whether [s] differs from the one at the last call. */
    fun isNew(s: Snapshot?): Boolean {
        if (any && s === snapshot && (s == null || (s.tick == tick && s.stats === stats))) return false
        any = true
        snapshot = s
        tick = s?.tick ?: 0
        stats = s?.stats
        return true
    }

    fun forget() {
        any = false
    }
}
