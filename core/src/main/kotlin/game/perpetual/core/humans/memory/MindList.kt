package game.perpetual.core.humans

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState
import java.lang.ref.WeakReference

/**
 * The [Mind] of each slot, so that it need not be looked up by id in `SimState.minds` again and again: that boxes the id and goes
 * through four places of memory. Somebody has the same mind as long as they live and ids are not used again, so an entry is right
 * while the slot has the id that it was made for.
 *
 * It holds on to neither the world nor its minds.
 */
internal class MindList {
    private var state = WeakReference<SimState>(null)
    private var minds = WeakReference<Array<Mind?>>(null)
    private val ids = IntArray(Limits.MAX_HUMANS)

    /** The mind of the living person in [slot], null if they have none. */
    fun of(s: SimState, slot: Int): Mind? {
        val kept = minds.get()?.takeIf { state.get() === s } ?: begin(s)
        val id = s.humans.id[slot]
        if (ids[slot] == id) return kept[slot]
        val found = s.minds[id] ?: return null
        ids[slot] = id
        kept[slot] = found
        return found
    }

    private fun begin(s: SimState): Array<Mind?> {
        ids.fill(NOBODY)
        state = WeakReference(s)
        return arrayOfNulls<Mind>(Limits.MAX_HUMANS).also { minds = WeakReference(it) }
    }

    private companion object {
        const val NOBODY = -1
    }
}

/** One for each thread, so that two worlds that run at once never see each other's people. */
private val listByThread = ThreadLocal<MindList>()

internal fun mindList(): MindList = listByThread.get() ?: MindList().also { listByThread.set(it) }

/** The mind of the living person in [slot], null if they have none. */
internal fun mindAt(s: SimState, slot: Int): Mind? = mindList().of(s, slot)
