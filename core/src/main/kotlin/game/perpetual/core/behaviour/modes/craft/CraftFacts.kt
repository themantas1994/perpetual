package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.TechTree

/**
 * What the rules need to know of a tree, worked out once: by action index, what kind of thing each action is. Actions are told apart
 * by what their nodes need where that says it, and else by their ids.
 */
internal class CraftFacts(val tree: TechTree) {
    private val actions = tree.actions

    /** The MOVE_FAST actions that make travel faster: all but the compass and the map. */
    val vehicles: IntArray = indexes { it.mode == Mode.MOVE_FAST && it.id != "navigate" && it.id != "map" }
    val vessels: IntArray = indexes { it.mode == Mode.CROSS_WATER }

    /** What kind of BUILD_WAY, MACHINE or ELECTRIC action each is, one of the constants of the rule. */
    val variant = IntArray(actions.size) {
        when (actions[it].id) {
            "buildBridge" -> CraftDay.BRIDGE
            "boreTunnel" -> CraftDay.TUNNEL
            "yoke" -> YOKE
            "turnMill" -> WATER_MILL
            "turnWindmill" -> WIND_MILL
            "crankDrive" -> CRANK
            "runEngine" -> ENGINE
            "generate" -> GENERATOR
            "splitAtom", "runReactor" -> REACTOR
            else -> 0
        }
    }

    /** Archivists and compilers renew a record instead of writing one. */
    val renews = BooleanArray(actions.size) { actions[it].id == "archive" || actions[it].id == "compile" }
    val isGuide = BooleanArray(actions.size) { actions[it].id == "navigate" || actions[it].id == "map" }

    /** Tiles from land of each vessel, [Int.MAX_VALUE] for no limit. */
    val range = IntArray(actions.size) {
        when (actions[it].id) {
            "raft", "paddle" -> CraftRates.RANGE_RAFT
            "sail", "buildBoat" -> CraftRates.RANGE_SAIL
            "buildShip" -> CraftRates.RANGE_SHIP
            else -> Int.MAX_VALUE
        }
    }

    /** A bit per [Good] that a day of this EXTRACT action can bring up. */
    val digs = IntArray(actions.size) {
        val named = mineralsOf(actions[it])
        when (named) {
            0 -> EARTH
            1 shl Good.COAL.ordinal -> named
            else -> MINERALS
        }
    }

    /** A bit per metal that this SMELT action can work. */
    val metals = IntArray(actions.size) { (mineralsOf(actions[it]) and METALS).let { own -> if (own == 0) METALS else own } }

    /** The good that a FUEL_MAKE action turns into fuel. */
    val fuelFrom = Array(actions.size) {
        val named = mineralsOf(actions[it])
        when {
            named and (1 shl Good.OIL.ordinal) != 0 -> Good.OIL
            named and (1 shl Good.COAL.ordinal) != 0 -> Good.COAL
            else -> Good.WOOD
        }
    }

    /** The number of the job that an action keeps in a settlement, -1 for none. All power works share one. */
    val jobKind = IntArray(actions.size) { -1 }
    val jobKinds: Int

    /** The number of a SPACE action among its own, -1 for other actions. */
    val mission = IntArray(actions.size) { -1 }
    val missions: Int

    /** The node that lets them read, -1 for none, and those that give a LINK action. */
    val writing: Int = actions.firstOrNull { it.id == "write" }?.givenBy ?: -1
    val linking: IntArray = nodesOf(Mode.LINK)
    val computing: IntArray = nodesOf(Mode.COMPUTE)
    val paper: Int = actions.firstOrNull { it.id == "makePaper" }?.givenBy ?: -1

    /** The nodes that let a person take in a broadcast: reading, or a way of signalling. */
    val hearing = LongArray(KNOWN_WORDS)

    init {
        var kinds = 0
        var space = 0
        var works = -1
        for (a in actions) {
            when (a.mode) {
                Mode.RECORD, Mode.BUILD_WAY -> jobKind[a.index] = kinds++

                Mode.SPACE -> {
                    jobKind[a.index] = kinds++
                    mission[a.index] = space++
                }

                Mode.ELECTRIC -> {
                    if (works < 0) works = kinds++
                    jobKind[a.index] = works
                }

                else -> Unit
            }
        }
        jobKinds = kinds
        for (node in linking + writing) if (node >= 0) hearing[node / Long.SIZE_BITS] = hearing[node / Long.SIZE_BITS] or (1L shl node)
        missions = space
    }

    private inline fun indexes(fits: (ActionDef) -> Boolean): IntArray = actions.filter(fits).map { it.index }.toIntArray()

    private fun nodesOf(mode: Mode): IntArray = actions.filter { it.mode == mode }.map { it.givenBy }.distinct().toIntArray()

    /** A bit per mineral [Good] whose tag the node of [a] asks for. */
    private fun mineralsOf(a: ActionDef): Int {
        var goods = 0
        for (group in tree.nodes[a.givenBy].needs) {
            for (good in Good.COPPER.ordinal..Good.URANIUM.ordinal) {
                if (group and (1 shl ResourceTag.valueOf(Good.entries[good].name).ordinal) != 0) goods = goods or (1 shl good)
            }
        }
        return goods
    }

    companion object {
        const val YOKE = 1
        const val WATER_MILL = 2
        const val WIND_MILL = 3
        const val CRANK = 4
        const val ENGINE = 5
        const val GENERATOR = 6
        const val REACTOR = 7
        val EARTH = (1 shl Good.STONE.ordinal) or (1 shl Good.CLAY.ordinal) or (1 shl Good.SAND.ordinal)
        val MINERALS = (Good.COPPER.ordinal..Good.URANIUM.ordinal).fold(0) { set, good -> set or (1 shl good) }
        val METALS = listOf(Good.COPPER, Good.TIN, Good.LEAD, Good.IRON, Good.PRECIOUS_METAL, Good.BAUXITE)
            .fold(0) { set, good -> set or (1 shl good.ordinal) }
    }
}

@Volatile
private var latest: CraftFacts? = null

/** The facts of [tree]. Only the latest are kept: they depend on the tree alone, so it does not matter who worked them out. */
internal fun craftFacts(tree: TechTree): CraftFacts {
    latest?.let { if (it.tree === tree) return it }
    return CraftFacts(tree).also { latest = it }
}
