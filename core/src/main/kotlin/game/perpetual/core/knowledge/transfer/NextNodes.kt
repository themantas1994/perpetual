package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree

/**
 * For each person the nodes that they lack and could take as far as their knowledge and their age go (spec 5.6, 5.7). Teachers,
 * pupils and discoverers all ask for them, many times a day, and they change only when somebody learns something or has a birthday.
 *
 * What is kept for a slot is compared with the person in it each time, so it is never out of date, whoever that is.
 */
internal class NextNodes(val tree: TechTree) {
    private val rules = NodeRules(tree)
    private val none = tree.nodes.size

    /** `slot * 6`: the answer, and what they knew when it was worked out. */
    val nodes = LongArray(Limits.MAX_HUMANS * KNOWN_LONGS)
    private val known = LongArray(Limits.MAX_HUMANS * KNOWN_LONGS)

    /** By slot: their age in years then, and one. 0 if nobody has asked yet. */
    private val years = IntArray(Limits.MAX_HUMANS)

    /** How many times somebody has learned something, and the slots of the last [LEARNERS] who did, each at its number. */
    var learned = 0
        private set
    private val learners = IntArray(LEARNERS)

    fun note(slot: Int) {
        learners[learned++ and LEARNERS - 1] = slot
    }

    /** The slot of the learner with this number, which is one of the last [LEARNERS]. */
    fun learner(number: Int): Int = learners[number and LEARNERS - 1]

    /** Brings the answer for [slot] up to date. Returns where it begins in [nodes]. */
    fun of(s: SimState, slot: Int): Int {
        val at = slot * KNOWN_LONGS
        val now = s.humans.known
        val age = (s.tick - s.humans.bornTick[slot]) / Limits.DAYS_PER_YEAR + 1
        if (years[slot] == age && known[at] == now[at] && known[at + 1] == now[at + 1] && known[at + 2] == now[at + 2] &&
            known[at + 3] == now[at + 3] && known[at + 4] == now[at + 4] && known[at + 5] == now[at + 5]
        ) {
            return at
        }
        years[slot] = age
        now.copyInto(known, at, at, at + KNOWN_LONGS)
        nodes.fill(0L, at, at + KNOWN_LONGS)
        val days = s.tick - s.humans.bornTick[slot]
        for (node in 0 until none) {
            if (days < rules.minAgeDays[node] || !rules.isNext(s.humans, slot, node)) continue
            val word = at + node / Long.SIZE_BITS
            nodes[word] = nodes[word] or (1L shl node)
        }
        return at
    }

    /** Whether the person in [teacher] knows something that the one in [learner] lacks and could take. */
    fun isAnyFor(s: SimState, teacher: Int, learner: Int): Boolean {
        val h = s.humans.known
        val from = teacher * KNOWN_LONGS
        val to = learner * KNOWN_LONGS
        // Most often they know the same
        val news = (h[from] and h[to].inv()) or (h[from + 1] and h[to + 1].inv()) or (h[from + 2] and h[to + 2].inv()) or
            (h[from + 3] and h[to + 3].inv()) or (h[from + 4] and h[to + 4].inv()) or (h[from + 5] and h[to + 5].inv())
        if (news == 0L) return false
        val at = of(s, learner)
        for (word in 0 until KNOWN_LONGS) if (h[from + word] and nodes[at + word] != 0L) return true
        return false
    }

    companion object {
        /** A power of two. */
        const val LEARNERS = 256
    }
}

/** One for each thread, so that two worlds that run at once do not write in each other's. */
private val nextByThread = ThreadLocal<NextNodes>()

internal fun nextNodes(tree: TechTree): NextNodes =
    nextByThread.get()?.takeIf { it.tree === tree } ?: NextNodes(tree).also { nextByThread.set(it) }
