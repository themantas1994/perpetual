package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.TechTree

/** What each kind of work can show (spec 5.3), found once for a tree. A tree without an action is fine. */
internal class Deeds(val tree: TechTree) {
    /** A bit per sign that the work can give, by the index of `Humans.doing`. */
    private val shows = IntArray(Instinct.entries.size + tree.actions.size)

    /** Node indexes, -1 if the tree has no such node. */
    val bellows = nodeOf(tree, "bellows")
    val chimney = nodeOf(tree, "chimney")

    init {
        for (action in tree.actions) {
            var bits = 0
            for ((sign, ids) in BY_WORK) if (action.id in ids) bits = bits or sign
            if (action.mode == Mode.HARVEST_ANIMAL || action.mode == Mode.HERD) bits = bits or ANIMAL_FOOD
            shows[Instinct.entries.size + action.index] = bits
        }
    }

    /** What a day of [doing] can show, 0 for no work. */
    fun of(doing: Int): Int = if (doing < 0) 0 else shows[doing]

    companion object {
        const val STONE_SPARKS = 1
        const val WOOD_SPARKS = 1 shl 1
        const val TANNING = 1 shl 2
        const val HEAVY = 1 shl 3
        const val ROLLING = 1 shl 4
        const val FIRING = 1 shl 5
        const val HOT = 1 shl 6
        const val PULP = 1 shl 7
        const val WEAVING = 1 shl 8
        const val GLASS = 1 shl 9
        const val COOKING = 1 shl 10
        const val BOILING = 1 shl 11
        const val MINING = 1 shl 12
        const val MILKING = 1 shl 13
        const val TAPPING = 1 shl 14
        const val DARKENING = 1 shl 15
        const val MOULD = 1 shl 16

        /** The work brings animal food into the store. */
        const val ANIMAL_FOOD = 1 shl 17

        private val BY_WORK = listOf(
            STONE_SPARKS to setOf("crack", "cut", "throw"),
            WOOD_SPARKS to setOf("dig", "chop", "carve"),
            TANNING to setOf("scrape"),
            HEAVY to setOf("dig", "carry", "buildHut", "chop"),
            ROLLING to setOf("chop", "drag"),
            FIRING to setOf("fireClay"),
            HOT to setOf("fireClay", "burnCharcoal", "smelt"),
            PULP to setOf("weave", "scrape"),
            WEAVING to setOf("weave"),
            GLASS to setOf("makeGlass"),
            COOKING to setOf("cook"),
            BOILING to setOf("cook", "distil", "fireClay"),
            MINING to setOf("mine"),
            MILKING to setOf("milk"),
            TAPPING to setOf("cut", "chop"),
            DARKENING to setOf("analyse", "smelt"),
            MOULD to setOf("observeSmall"),
        )

        private fun nodeOf(tree: TechTree, id: String): Int = tree.nodes.indexOfFirst { it.id == id }
    }
}
