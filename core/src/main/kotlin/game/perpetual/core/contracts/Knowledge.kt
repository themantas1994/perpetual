package game.perpetual.core.contracts

/** Something a person must have met before a node can be discovered (spec 5.2). */
sealed interface Exposure {
    data class MaterialSeen(val handled: Boolean, val min: Map<String, Float>) : Exposure

    data class DepositSeen(val handled: Boolean, val anyOf: List<Deposit>, val min: Float) : Exposure

    /** [index] in the order of spec 5.3. */
    data class PhenomenonSeen(val index: Int) : Exposure

    /** [index] is 0 to 9, in the order of spec 5.4. */
    data class Experience(val index: Int, val atLeast: Int) : Exposure

    /** [index] is 0 to 10 for the instincts, then the actions. */
    data class Did(val index: Int, val atLeast: Int) : Exposure
}

/** [needs] has one tag mask per group. [gives] and [improves] hold action indexes. */
class TechNode(
    val index: Int,
    val id: String,
    val name: String,
    val era: Int,
    val knowledge: IntArray,
    val knowledgeAny: List<IntArray>,
    val exposure: List<Exposure>,
    val needs: IntArray,
    val gives: IntArray,
    val improves: IntArray,
    val visible: Boolean,
    val minAge: Int,
    val dailyChance: Float,
)

/** [givenBy] is the index of the node that gives it. */
class ActionDef(val index: Int, val id: String, val serves: Purpose, val mode: Mode, val tier: Int, val givenBy: Int)

/** Nodes and actions in the order of the data file, phenomena in the order of spec 5.3. */
class TechTree(val nodes: List<TechNode>, val actions: List<ActionDef>, val phenomena: List<String>, val version: Int) {
    private val nodeById = nodes.associateBy { it.id }
    private val actionById = actions.associateBy { it.id }

    fun node(id: String): TechNode = nodeById[id] ?: throw NoSuchElementException("no node '$id'")

    fun action(id: String): ActionDef = actionById[id] ?: throw NoSuchElementException("no action '$id'")
}
