package game.perpetual.app.session

import game.perpetual.core.contracts.Snapshot

/** The three snapshots of spec 9.4, filled in turn, so that the one that is filled is always the oldest. */
internal class SnapshotBuffers {
    private val ring = arrayOfNulls<Snapshot>(3)
    private var at = 0

    fun next(side: Int): Snapshot {
        val buffer = ring[at]?.takeIf { it.side == side } ?: Snapshot(side).also { ring[at] = it }
        at = (at + 1) % ring.size
        return buffer
    }

    /** Lets go of all but [shown]; they are made again when needed. */
    fun trim(shown: Snapshot?) {
        for (i in ring.indices) if (ring[i] !== shown) ring[i] = null
    }
}
