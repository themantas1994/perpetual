package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree

/**
 * What each node asks of its discoverer, laid out in arrays (spec 5.6): masks of the earlier nodes and of the phenomena, then the
 * exposures that are a value to reach. Made once for a tree.
 */
internal class NodeRules(val tree: TechTree) {
    private val nodes = tree.nodes.size
    private val deeds = Instinct.entries.size + tree.actions.size

    /** The latest of the earlier nodes, -1 for none. It is the one most often missing, so it is asked about first. */
    private val latest = IntArray(nodes) { tree.nodes[it].knowledge.maxOrNull() ?: -1 }

    /** `node * 6`: a bit for each earlier node, of which all are needed. */
    private val earlier = LongArray(nodes * KNOWN_LONGS)

    /** `group * 6`: a bit for each earlier node of which any one will do. The groups of a node are together. */
    private val choices: LongArray
    private val firstChoice = IntArray(nodes + 1)

    private val phenomena = LongArray(nodes)
    private val firstDemand = IntArray(nodes + 1)

    /** Three numbers a demand: its kind, which value it is about, and how much is asked. */
    private val demands: IntArray

    val minAgeDays = IntArray(nodes) { tree.nodes[it].minAge * Limits.DAYS_PER_YEAR }

    /** The ordinal of the purpose of the node's first action. */
    val purpose = IntArray(nodes) { i ->
        val node = tree.nodes[i]
        val action = node.gives.firstOrNull() ?: node.improves.firstOrNull()
        if (action == null) -1 else tree.actions[action].serves.ordinal
    }

    init {
        val groups = ArrayList<Long>()
        val asked = ArrayList<Int>()
        for (node in tree.nodes) {
            val i = node.index
            for (word in 0 until KNOWN_LONGS) earlier[i * KNOWN_LONGS + word] = wordOf(node.knowledge, word)
            for (group in node.knowledgeAny) for (word in 0 until KNOWN_LONGS) groups += wordOf(group, word)
            firstChoice[i + 1] = groups.size / KNOWN_LONGS
            for (exposure in node.exposure) add(node, exposure, asked)
            firstDemand[i + 1] = asked.size / DEMAND
        }
        choices = groups.toLongArray()
        demands = asked.toIntArray()
    }

    private fun wordOf(nodes: IntArray, word: Int): Long {
        var bits = 0L
        for (node in nodes) if (node / Long.SIZE_BITS == word) bits = bits or (1L shl node)
        return bits
    }

    private fun add(node: TechNode, exposure: Exposure, asked: ArrayList<Int>) {
        fun ask(kind: Int, what: Int, least: Int) {
            asked += kind
            asked += what
            asked += least
        }
        when (exposure) {
            is Exposure.PhenomenonSeen -> phenomena[node.index] = phenomena[node.index] or (1L shl exposure.index)

            is Exposure.Experience -> {
                val inDays = exposure.index == Counter.GROUP_YEARS.ordinal || exposure.index == Counter.CROWDED_LIVING.ordinal
                ask(EXPERIENCE, exposure.index, if (inDays) exposure.atLeast * Limits.DAYS_PER_YEAR else exposure.atLeast)
            }

            is Exposure.Did -> ask(DID, exposure.index, exposure.atLeast)

            is Exposure.MaterialSeen -> {
                val kind = if (exposure.handled) HANDLED else SEEN
                for ((property, least) in exposure.min) ask(kind, PROPERTIES.getValue(property), tenths(least))
                val hard = exposure.min["hardness"]
                val edge = exposure.min["edge"]
                // Both in one material, not each in another (5.2)
                if (hard != null && edge != null) ask(kind, HARD_AND_EDGED, tenths(minOf(hard, edge)))
            }

            is Exposure.DepositSeen -> {
                var any = 0
                for (deposit in exposure.anyOf) any = any or (1 shl deposit.ordinal)
                ask(if (exposure.handled) DEPOSIT_HANDLED else DEPOSIT_SEEN, any, tenths(exposure.min))
            }
        }
    }

    /** Whether they lack the node and know what comes before it. */
    fun isNext(h: Humans, slot: Int, node: Int): Boolean {
        if (knowsNode(h, slot, node) || (latest[node] >= 0 && !knowsNode(h, slot, latest[node]))) return false
        val known = slot * KNOWN_LONGS
        val first = node * KNOWN_LONGS
        for (word in 0 until KNOWN_LONGS) if (earlier[first + word] and h.known[known + word].inv() != 0L) return false
        for (group in firstChoice[node] until firstChoice[node + 1]) if (!knowsOneOf(h, known, group)) return false
        return true
    }

    private fun knowsOneOf(h: Humans, known: Int, group: Int): Boolean {
        for (word in 0 until KNOWN_LONGS) if (choices[group * KNOWN_LONGS + word] and h.known[known + word] != 0L) return true
        return false
    }

    /** Whether they have met all that the node asks to have been seen, handled, lived or done (spec 5.2). */
    fun isExposed(h: Humans, slot: Int, node: Int): Boolean {
        if (phenomena[node] and h.phenomena[slot].inv() != 0L) return false
        for (i in firstDemand[node] until firstDemand[node + 1]) {
            if (!isMet(h, slot, demands[i * DEMAND], demands[i * DEMAND + 1], demands[i * DEMAND + 2])) return false
        }
        return true
    }

    private fun isMet(h: Humans, slot: Int, kind: Int, what: Int, least: Int): Boolean = when (kind) {
        EXPERIENCE -> h.experience[slot * COUNTERS + what] >= least

        DID -> h.did[slot * deeds + what] >= least

        HANDLED -> h.bestHandled[slot * SENSES + what] >= least

        // What was handled was seen as well
        SEEN -> maxOf(h.bestSeen[slot * SENSES + what], h.bestHandled[slot * SENSES + what]) >= least

        else -> {
            var best = 0
            for (i in 0 until DEPOSITS) {
                if (what and (1 shl i) == 0) continue
                val at = slot * SENSES + FIRST_DEPOSIT + i
                best = maxOf(best, h.bestHandled[at].toInt())
                if (kind == DEPOSIT_SEEN) best = maxOf(best, h.bestSeen[at].toInt())
            }
            best >= least
        }
    }

    /** The mean skill in the earlier nodes that they know, 0 if there are none. */
    fun earlierSkill(h: Humans, slot: Int, node: Int): Float {
        val n = tree.nodes[node]
        var sum = 0
        var known = 0
        for (i in n.knowledge) {
            sum += h.skill[slot * nodes + i]
            known++
        }
        for (g in n.knowledgeAny.indices) {
            for (i in n.knowledgeAny[g]) {
                if (!knowsNode(h, slot, i)) continue
                sum += h.skill[slot * nodes + i]
                known++
            }
        }
        return if (known == 0) 0f else sum.toFloat() / known
    }

    private companion object {
        const val DEMAND = 3
        const val EXPERIENCE = 0
        const val DID = 1
        const val HANDLED = 2
        const val SEEN = 3
        const val DEPOSIT_HANDLED = 4
        const val DEPOSIT_SEEN = 5
        val COUNTERS = Counter.entries.size
        val DEPOSITS = Deposit.entries.size
        val PROPERTIES = mapOf("hardness" to HARDNESS, "edge" to EDGE, "fertility" to FERTILITY, "poison" to POISON, "fuel" to FUEL)

        /** Rounded up, as what was seen is rounded down. */
        fun tenths(least: Float): Int = StrictMath.ceil((least * 10 - ROUNDING).toDouble()).toInt()
    }
}
