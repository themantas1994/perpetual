package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.TechTree

/** What teaching and copying ask of a tree, found once for each tree. A tree without one of the named nodes is fine. */
internal class TransferFacts(val tree: TechTree) {
    /** Lacking a node and knowing what comes before it, as discovery asks too. */
    val rules = NodeRules(tree)

    /** Node indexes, -1 if the tree has no such node. */
    val speech = tree.nodes.indexOfFirst { it.id == "speech" }
    val writing = tree.nodes.indexOfFirst { it.id == "writing" }

    /** The index of the action that teaches by signs, -1 if there is none. */
    val signal = tree.actions.indexOfFirst { it.id == "signal" }

    val visible = BooleanArray(tree.nodes.size) { tree.nodes[it].visible }

    /** The place of each node when they are sorted by era and then by index. */
    val rank = IntArray(tree.nodes.size)

    /** For each action the visible nodes that someone doing it is seen to use: the one that gives it and those that better it. */
    val shows: Array<IntArray>

    private val tiers = FloatArray(tree.actions.size) {
        val action = tree.actions[it]
        KnowledgeRates.TIER[if (action.mode == Mode.TALK || action.mode == Mode.CLASS) action.tier else 0]
    }

    init {
        tree.nodes.sortedWith(compareBy({ it.era }, { it.index })).forEachIndexed { place, node -> rank[node.index] = place }
        val seen = Array(tree.actions.size) { ArrayList<Int>() }
        for (action in tree.actions) if (action.givenBy >= 0) seen[action.index] += action.givenBy
        for (node in tree.nodes) for (action in node.improves) seen[action] += node.index
        shows = Array(tree.actions.size) { a -> seen[a].filter { visible[it] }.toIntArray() }
    }

    /** `TIER` of a lesson given by someone whose action is [action]; someone who is not at a teaching action teaches as by talk. */
    fun tierOf(action: Int): Float = if (action >= 0 && action < tiers.size) tiers[action] else KnowledgeRates.TIER[0]
}

// A figure of the tree alone, which can be worked out again at any time
@Volatile
private var lastFacts: TransferFacts? = null

internal fun transferFacts(tree: TechTree): TransferFacts = lastFacts?.takeIf { it.tree === tree }
    ?: TransferFacts(tree).also { lastFacts = it }
