package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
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

    /** The actions of each mode, in the order of the tree. */
    val byMode: Array<IntArray> = Array(Mode.entries.size) { m -> actions.filter { it.mode.ordinal == m }.map { it.index }.toIntArray() }

    /** By mode and by purpose: the nodes that give such an action. */
    val modeNodes: LongArray = LongArray(Mode.entries.size * KNOWN_WORDS)
    val purposeNodes: LongArray = LongArray(Purpose.entries.size * KNOWN_WORDS)

    /**
     * By purpose: its actions in the order of the nodes that give them, as their places in the arrays that follow. Everything that
     * choosing asks of an action stands there side by side.
     */
    val choiceStart = IntArray(Purpose.entries.size + 1)
    val choiceAction: IntArray
    val choiceNode: IntArray
    val choiceWord: IntArray
    val choiceBit: LongArray
    val choiceDays: IntArray
    val choiceTier: FloatArray

    /** 0 for no trait, 1 for strength, 2 for dexterity. */
    val choiceTrait: ByteArray
    val choiceMachine: BooleanArray
    val choiceMode: ByteArray

    /** What it needs: a tag of each of two groups, [NO_NEED] for a group that it does not have, and all its groups if they are more. */
    val choiceNeed: IntArray
    val choiceNeedToo: IntArray
    val choiceNeeds: Array<IntArray?>

    /** By action: the nodes that make it better. */
    val improvers: Array<IntArray> = Array(actions.size) { a -> nodes.filter { a in it.improves }.map { it.index }.toIntArray() }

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
        val all = Purpose.entries.flatMap { p -> nodes.flatMap { n -> n.gives.map { actions[it] }.filter { it.serves == p } } }
        for (a in all) choiceStart[a.serves.ordinal + 1]++
        for (p in Purpose.entries.indices) choiceStart[p + 1] += choiceStart[p]
        choiceAction = IntArray(all.size) { all[it].index }
        choiceNode = IntArray(all.size) { all[it].givenBy }
        choiceWord = IntArray(all.size) { all[it].givenBy ushr 6 }
        choiceBit = LongArray(all.size) { 1L shl (all[it].givenBy and 63) }
        choiceDays = IntArray(all.size) { nodes[all[it].givenBy].minAge * Limits.DAYS_PER_YEAR }
        choiceTier = FloatArray(all.size) { tierOf(all[it]) }
        choiceTrait = ByteArray(all.size) { traitKind(all[it].mode) }
        choiceMachine = BooleanArray(all.size) { isMachineWork(all[it].mode) }
        choiceMode = ByteArray(all.size) { all[it].mode.ordinal.toByte() }
        val needs = all.map { nodes[it.givenBy].needs }
        choiceNeed = IntArray(all.size) { needs[it].getOrElse(0) { NO_NEED } }
        choiceNeedToo = IntArray(all.size) { needs[it].getOrElse(1) { NO_NEED } }
        choiceNeeds = Array(all.size) { i -> needs[i].takeIf { it.size > 2 } }
        for (a in actions) {
            add(modeNodes, a.mode.ordinal, a.givenBy)
            add(purposeNodes, a.serves.ordinal, a.givenBy)
        }
        for (n in nodes) {
            for (earlier in n.knowledge) add(before, n.index, earlier)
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

    private fun List<TechNode>.indexes(): IntArray = map { it.index }.toIntArray()

    private fun nodeIndex(id: String): Int = nodes.firstOrNull { it.id == id }?.index ?: -1

    private fun giver(action: String): Int = actions.firstOrNull { it.id == action }?.givenBy ?: -1
}

/** Stands for a group of needs that there is not. */
internal const val NO_NEED = 0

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
