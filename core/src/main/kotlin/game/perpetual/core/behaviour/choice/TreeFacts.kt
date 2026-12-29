package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree

/** Longs of [game.perpetual.core.contracts.Humans.known] for each person. */
internal const val KNOWN_WORDS = 6

/** What choosing asks of a tech tree again and again, worked out once. A set of nodes is [KNOWN_WORDS] longs, as in `known`. */
internal class TreeFacts(val tree: TechTree) {
    private val nodes = tree.nodes
    private val actions = tree.actions

    /** The actions that serve each purpose, and those of each mode, in the order of the tree. */
    val byPurpose: Array<IntArray> = Array(Purpose.entries.size) { p -> actionsWhere { it.serves.ordinal == p } }
    val byMode: Array<IntArray> = Array(Mode.entries.size) { m -> actionsWhere { it.mode.ordinal == m } }

    /** By mode and by purpose: the nodes that give such an action. */
    val modeNodes: LongArray = LongArray(Mode.entries.size * KNOWN_WORDS)
    val purposeNodes: LongArray = LongArray(Purpose.entries.size * KNOWN_WORDS)

    /** By action: the nodes that make it better. */
    val improvers: LongArray = LongArray(actions.size * KNOWN_WORDS)

    /** By action: the same nodes one by one. */
    val improverList: Array<IntArray> = Array(actions.size) { a -> nodes.filter { a in it.improves }.map { it.index }.toIntArray() }

    /** By node: the nodes that must all be known before it. */
    private val before = LongArray(nodes.size * KNOWN_WORDS)
    private val beforeAny: Array<Array<LongArray>> = Array(nodes.size) { n -> nodes[n].knowledgeAny.map(::setOf).toTypedArray() }

    /** By node: the purpose of its first action, -1 if it gives none. */
    val nodePurpose: ByteArray = ByteArray(nodes.size) { n ->
        nodes[n].gives.firstOrNull()?.let { actions[it].serves.ordinal.toByte() } ?: -1
    }

    /** The nodes that need power within reach. */
    val powerNodes: LongArray = setOf(nodes.filter { node -> node.needs.any { it == 1 shl ResourceTag.POWER.ordinal } }.indexes())

    /** The nodes whose actions a child under 6 can do. */
    val infantNodes: LongArray = setOf(nodes.filter { it.minAge < BehaviourRates.WORK_AGE && it.gives.isNotEmpty() }.indexes())

    /** The nodes that show the way, so that targets are not lost. */
    val mapNodes: LongArray = setOf(actions.filter { it.id == "navigate" || it.id == "map" }.map { it.givenBy }.toIntArray())

    val wheel: Int = nodeIndex("wheel")
    val keelShip: Int = nodeIndex("keel-ship")
    val railway: Int = nodeIndex("railway")
    val jetEngine: Int = nodeIndex("jet-engine")

    /** The nodes that give these actions, -1 if the tree has none. */
    val signal: Int = giver("signal")
    val talk: Int = giver("talk")
    val planVillage: Int = giver("planVillage")
    val keepLaw: Int = giver("keepLaw")
    val drain: Int = giver("drain")
    val tendFire: Int = giver("tendFire")
    val carryFire: Int = giver("carryFire")

    /** The action `wearHides`, -1 if the tree has none. */
    val wearHides: Int = actions.firstOrNull { it.id == "wearHides" }?.index ?: -1

    init {
        for (a in actions) {
            add(modeNodes, a.mode.ordinal, a.givenBy)
            add(purposeNodes, a.serves.ordinal, a.givenBy)
        }
        for (n in nodes) {
            for (earlier in n.knowledge) add(before, n.index, earlier)
            for (a in n.improves) add(improvers, a, n.index)
        }
    }

    /** Whether the person whose `known` begins at [at] knows what comes before [node]. */
    fun isReadyFor(known: LongArray, at: Int, node: Int): Boolean {
        for (w in 0 until KNOWN_WORDS) {
            val needed = before[node * KNOWN_WORDS + w]
            if (known[at + w] and needed != needed) return false
        }
        for (choice in beforeAny[node]) if (!anyKnown(known, at, choice, 0)) return false
        return true
    }

    private fun setOf(indexes: IntArray): LongArray = LongArray(KNOWN_WORDS).also { set -> for (i in indexes) add(set, 0, i) }

    private fun add(sets: LongArray, row: Int, node: Int) {
        val word = row * KNOWN_WORDS + (node ushr 6)
        sets[word] = sets[word] or (1L shl (node and 63))
    }

    private fun actionsWhere(test: (game.perpetual.core.contracts.ActionDef) -> Boolean): IntArray =
        actions.filter(test).map { it.index }.toIntArray()

    private fun List<TechNode>.indexes(): IntArray = map { it.index }.toIntArray()

    private fun nodeIndex(id: String): Int = nodes.firstOrNull { it.id == id }?.index ?: -1

    private fun giver(action: String): Int = actions.firstOrNull { it.id == action }?.givenBy ?: -1
}

/** Whether [known], from [at], has a node of the set of [sets] that begins at [from]. */
internal fun anyKnown(known: LongArray, at: Int, sets: LongArray, from: Int): Boolean {
    for (w in 0 until KNOWN_WORDS) if (known[at + w] and sets[from + w] != 0L) return true
    return false
}

@Volatile
private var latestFacts: TreeFacts? = null

/** The facts of [tree]. Only the latest are kept: they depend on the tree alone, so it does not matter who worked them out. */
internal fun factsOf(tree: TechTree): TreeFacts {
    latestFacts?.let { if (it.tree === tree) return it }
    return TreeFacts(tree).also { latestFacts = it }
}
