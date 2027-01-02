package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import game.perpetual.core.humans.changeBond

/**
 * The player's gift (spec 5.9): [node] and every earlier node that the person lacks, the first listed of a choice of which they know
 * none. Neither age nor resources are asked. Each raises a GIFT; `other` is [node] for those that only came along with it. Returns the nodes given, each after those it needs, empty if there was nothing to give.
 */
fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray {
    val h = s.humans
    val slot = h.slotOf(human)
    if (slot < 0 || node !in s.tree.nodes.indices || knowsNode(h, slot, node)) return IntArray(0)
    val given = ArrayList<Int>()

    fun give(next: Int) {
        if (knowsNode(h, slot, next)) return
        val wanted = s.tree.nodes[next]
        for (earlier in wanted.knowledge) give(earlier)
        for (choice in wanted.knowledgeAny) if (choice.none { knowsNode(h, slot, it) }) give(choice.first())
        val firstEver = acquire(s, slot, next)
        ctx.events += SimEvent(
            s.tick,
            EventKind.GIFT,
            actor = human,
            other = if (next == node) -1 else node,
            tile = h.tile[slot],
            tag = wanted.id,
            actorName = h.name[slot],
            keep = firstEver,
        )
        given += next
    }

    give(node)
    return given.toIntArray()
}

/** Takes [node] away, with its skill, and the known nodes that cannot be without it (spec 8.1). Returns what was taken. */
fun forget(s: SimState, human: Int, node: Int): IntArray {
    val h = s.humans
    val slot = h.slotOf(human)
    if (slot < 0 || node !in s.tree.nodes.indices || !knowsNode(h, slot, node)) return IntArray(0)
    val taken = LinkedHashSet<Int>()

    fun take(next: Int) {
        val word = slot * KNOWN_LONGS + next / Long.SIZE_BITS
        h.known[word] = h.known[word] and (1L shl next).inv()
        h.skill[slot * s.tree.nodes.size + next] = 0
        h.lastUsed[slot * s.tree.nodes.size + next] = 0
        taken += next
    }

    take(node)
    var more = true
    while (more) {
        more = false
        for (known in s.tree.nodes) {
            if (!knowsNode(h, slot, known.index)) continue
            val isBare = known.knowledge.any { it in taken } ||
                known.knowledgeAny.any { choice -> choice.any { it in taken } && choice.none { knowsNode(h, slot, it) } }
            if (isBare) {
                take(known.index)
                more = true
            }
        }
    }
    return taken.toIntArray()
}

/**
 * One day of a lesson in [node] by the person in the slot [teacher] to the one in [learner] (spec 5.7). True if it took. The tier is
 * that of the action the teacher is at.
 */
fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean =
    teach(s, teacher, learner, node, ctx, BuiltDiscoveryParts)

internal fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext, parts: DiscoveryParts): Boolean {
    val h = s.humans
    if (teacher !in 0 until h.count || learner !in 0 until h.count || node !in s.tree.nodes.indices) return false
    val facts = transferFacts(s.tree)
    if (h.health[teacher] <= 0f || !knowsNode(h, teacher, node) || !canTake(s, facts, learner, node)) return false
    val action = h.action[teacher].toInt()
    val isSpoken = action != facts.signal && knowsNode(h, teacher, facts.speech) && knowsNode(h, learner, facts.speech)
    if (!facts.visible[node] && !isSpoken) return false
    val chance = KnowledgeRates.LESSON_CHANCE * facts.tierOf(action) *
        (KnowledgeRates.SKILL_BASE + h.skill[teacher * s.tree.nodes.size + node] / KnowledgeRates.MOST_SKILL.toFloat()) *
        (KnowledgeRates.MEMORY_BASE + h.traits[learner * TRAITS + Trait.MEMORY.ordinal])
    // Understanding is at most 1, so most days are over before the resources and the languages are looked up
    val draw = ctx.rng(Stream.KNOWLEDGE).float()
    if (draw >= chance || !meetsNeeds(s, learner, s.tree.nodes[node], ctx, parts)) return false
    if (draw >= chance * understanding(s, languagesOf(s, teacher), languagesOf(s, learner))) return false
    acquire(s, learner, node)
    ctx.events += lessonEvent(s, learner, teacher, node)
    count(h, teacher, Counter.PUPILS_TAUGHT, 1)
    changeBond(s, h.id[teacher], h.id[learner], KnowledgeRates.LESSON_BOND)
    return true
}

/** [days] of doing what the node gives, or half as many for a node that betters it (spec 5.8). */
fun practise(s: SimState, slot: Int, node: Int, days: Float) {
    val h = s.humans
    if (slot !in 0 until h.count || node !in s.tree.nodes.indices || !(days > 0f) || !knowsNode(h, slot, node)) return
    val at = slot * s.tree.nodes.size + node
    h.lastUsed[at] = useUnit(s.tick)
    val skill = h.skill[at].toInt()
    val gain = KnowledgeRates.PRACTICE_GAIN * (1 - skill / KnowledgeRates.MOST_SKILL.toFloat()) *
        (KnowledgeRates.MEMORY_BASE + h.traits[slot * TRAITS + Trait.MEMORY.ordinal]) * days
    h.skill[at] = minOf(KnowledgeRates.MOST_SKILL, skill + wholePoints(s, slot, node, gain)).toByte()
}

/** The node that the teacher should teach next, -1 if there is none (spec 5.7). */
fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int = nextLesson(s, teacher, learner, ctx, BuiltDiscoveryParts)

/**
 * Of what the teacher knows and the learner could take today, the node of the earliest era, and among those the first of the tree.
 * A node is taken only after those before it, so an earlier node that is lacking is the one taught.
 */
internal fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext, parts: DiscoveryParts): Int {
    val h = s.humans
    if (teacher !in 0 until h.count || learner !in 0 until h.count || h.health[teacher] <= 0f) return -1
    val facts = transferFacts(s.tree)
    val isSpoken = h.action[teacher].toInt() != facts.signal &&
        knowsNode(h, teacher, facts.speech) && knowsNode(h, learner, facts.speech)
    if (h.health[learner] <= 0f) return -1
    val next = nextNodes(s.tree)
    val at = next.of(s, learner)
    var tags = 0
    var tagsKnown = false
    var best = -1
    var bestRank = Int.MAX_VALUE
    for (word in 0 until KNOWN_LONGS) {
        var bits = h.known[teacher * KNOWN_LONGS + word] and next.nodes[at + word]
        while (bits != 0L) {
            val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
            bits = bits and (bits - 1)
            if (facts.rank[node] >= bestRank || (!isSpoken && !facts.visible[node])) continue
            val needs = s.tree.nodes[node].needs
            if (needs.isNotEmpty()) {
                if (!tagsKnown) {
                    tags = tagsInReach(s, learner, parts.reachOf(s, learner), ctx)
                    tagsKnown = true
                }
                if (!hasEach(needs, tags)) continue
            }
            best = node
            bestRank = facts.rank[node]
        }
    }
    return best
}

/**
 * Gives the node at skill 5, without a teacher, if the learner knows what comes before it, is old enough and has its needs within
 * reach (spec 5.7). A node that cannot be seen takes speech. The chance is the caller's.
 */
fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean = learn(s, learner, node, ctx, BuiltDiscoveryParts)

internal fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext, parts: DiscoveryParts): Boolean {
    val h = s.humans
    if (learner !in 0 until h.count || node !in s.tree.nodes.indices) return false
    val facts = transferFacts(s.tree)
    if (!canTake(s, facts, learner, node) || (!facts.visible[node] && !knowsNode(h, learner, facts.speech))) return false
    if (!meetsNeeds(s, learner, s.tree.nodes[node], ctx, parts)) return false
    acquire(s, learner, node)
    ctx.events += lessonEvent(s, learner, -1, node)
    return true
}

private const val TRAITS = 8
