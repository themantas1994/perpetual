package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tick

/** The day as `Humans.lastUsed` counts it. */
internal fun useUnit(tick: Tick): Short = (tick / DiscoveryRates.CHECK_EVERY).toShort()

/** Whether they are alive and on this world. */
internal fun isPresent(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0f && s.humans.awayUntil[slot] <= s.tick

/** Alive, old enough, without the node and with all that comes before it (spec 5.7). What is within reach is not asked. */
internal fun canTake(s: SimState, facts: TransferFacts, slot: Int, node: Int): Boolean {
    val h = s.humans
    // Most fail for a missing earlier node, which is found soonest
    return h.health[slot] > 0f && facts.rules.isNext(h, slot, node) && s.tick - h.bornTick[slot] >= facts.rules.minAgeDays[node]
}

/**
 * Puts the node in someone's head at the skill of a beginner. True if nobody in this world has known it before. The node is held by
 * a living person from now on, so that its loss is told even if they are gone before the next day.
 */
internal fun acquire(s: SimState, slot: Int, node: Int): Boolean {
    val h = s.humans
    val word = slot * KNOWN_LONGS + node / Long.SIZE_BITS
    h.known[word] = h.known[word] or (1L shl node)
    nextNodes(s.tree).note(slot)
    val at = slot * s.tree.nodes.size + node
    h.skill[at] = KnowledgeRates.NEW_SKILL.toByte()
    h.lastUsed[at] = useUnit(s.tick)
    s.nodeState[node] = HELD_BY_THE_LIVING
    val firstEver = s.firstKnown[node] < 0
    if (firstEver) s.firstKnown[node] = s.tick
    return firstEver
}

/** [teacher] is a slot, -1 for a record or for watching. Lessons go to no chronicle. */
internal fun lessonEvent(s: SimState, learner: Int, teacher: Int, node: Int): SimEvent {
    val h = s.humans
    return SimEvent(
        s.tick,
        EventKind.LESSON,
        actor = h.id[learner],
        other = if (teacher < 0) -1 else h.id[teacher],
        tile = h.tile[learner],
        tag = s.tree.nodes[node].id,
        actorName = h.name[learner],
        otherName = if (teacher < 0) null else h.name[teacher],
    )
}

/** Values of `SimState.nodeState`. */
internal const val HELD_BY_NOBODY: Byte = 0
internal const val HELD_BY_THE_LIVING: Byte = 1
internal const val HELD_ONLY_BY_SOULS_OR_RECORDS: Byte = 2

/**
 * [amount] of skill as whole points, so that over many days the mean is [amount]: skills are whole numbers, and most days give less
 * than one. The fraction becomes a point by a number made from the day, the person and the node alone, so that a run can be
 * repeated. `practise` has no random stream to draw from.
 */
internal fun wholePoints(s: SimState, slot: Int, node: Int, amount: Float): Int {
    val whole = amount.toInt()
    var x = s.spec.seed + GOLDEN * ((s.tick.toLong() shl 32) or (s.humans.id[slot].toLong() shl 9) or node.toLong())
    x = (x xor (x ushr 30)) * MIX_ONE
    x = (x xor (x ushr 27)) * MIX_TWO
    x = x xor (x ushr 31)
    val draw = (x ushr (Long.SIZE_BITS - FLOAT_BITS)).toInt() * (1f / (1 shl FLOAT_BITS))
    return if (draw < amount - whole) whole + 1 else whole
}

// The finaliser of SplitMix64
private const val GOLDEN = -0x61c8864680b583ebL
private const val MIX_ONE = -0x40a7b892e31b1a47L
private const val MIX_TWO = -0x6b2fb644ecceee15L
private const val FLOAT_BITS = 24
