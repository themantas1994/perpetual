package game.perpetual.core.behaviour.craft

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader

/** The shipped tech tree. */
internal val craftTree: TechTree by lazy {
    TreeLoader.load(checkNotNull(TreeLoader::class.java.getResourceAsStream("/tech-tree.json")).reader().readText())
}

internal fun SimState.knowsNode(slot: Int, node: Int): Boolean = humans.known[slot * 6 + node / 64] and (1L shl (node % 64)) != 0L

internal fun SimState.learnNode(slot: Int, node: Int) {
    val at = slot * 6 + node / 64
    humans.known[at] = humans.known[at] or (1L shl (node % 64))
}

/** Answers for the modules that are not there yet, and notes what was asked of them. */
internal class FakeCraftParts : CraftParts {
    var effect = 2f
    var reach = 5
    var able = true

    /** The effect of single actions, where it matters which of them is the better. */
    val effects = HashMap<String, Float>()
    val handled = ArrayList<Int>()
    val taught = ArrayList<Triple<Int, Int, Int>>()
    val learned = ArrayList<Pair<Int, Int>>()

    override fun effect(s: SimState, slot: Int, a: ActionDef): Float = effects[a.id] ?: effect

    override fun reachOf(s: SimState, slot: Int): Int = reach

    override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = able && s.knowsNode(slot, a.givenBy)

    override fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean {
        learned += learner to node
        s.learnNode(learner, node)
        return true
    }

    override fun handle(s: SimState, slot: Int, tile: Int) {
        handled += tile
    }

    override fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int = s.tree.nodes.firstOrNull { node ->
        s.knowsNode(teacher, node.index) && !s.knowsNode(learner, node.index)
    }?.index ?: -1

    override fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean {
        taught += Triple(teacher, learner, node)
        return true
    }
}

/** A world of 32 x 32 tiles of moist loam with the real tree, one settlement in the middle and the rules under test. */
internal class CraftKit(side: Int = 32, seed: Long = 1, keeps: Boolean = true) {
    val parts = FakeCraftParts()
    val rules = craftRules(parts, keeps)
    val s: SimState = makeState(side = side, tree = craftTree) {
        world.moisture.fill(50)
        tick = 10
    }
    val ctx: FakeContext = makeContext(seed, s)
    val home: TileIndex = tile(side / 2, side / 2)
    val town: Settlement = town(home)

    fun tile(x: Int, y: Int): TileIndex = y * s.world.side + x

    /** Every resource beside every tile. */
    fun everythingInReach() = ResourceTag.entries.forEach { ctx.resources.distances[it] = 0 }

    /** No resource anywhere, so that nothing that needs one can be done. */
    fun nothingInReach() {
        parts.able = false
        ctx.resources.distances.clear()
    }

    fun town(at: TileIndex): Settlement {
        val town = Settlement(s.nextId++, "Ford", at, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f)
        s.settlements += town
        return town
    }

    fun action(id: String): ActionDef = s.tree.action(id)

    fun rule(id: String): ModeRule = checkNotNull(rules[action(id).mode])

    /** An adult member of [of] on its home tile who knows these actions. Returns the slot. */
    fun person(vararg actions: String, of: Settlement? = town, at: TileIndex = of?.home ?: home): Int {
        val id = s.makeHuman { slot ->
            settlement[slot] = of?.id ?: -1
            tile[slot] = at
        }
        val slot = s.humans.slotOf(id)
        actions.forEach { teachAction(slot, it) }
        return slot
    }

    fun teachAction(slot: Int, action: String) = s.learnNode(slot, action(action).givenBy)

    fun teachNode(slot: Int, node: String) = s.learnNode(slot, s.tree.node(node).index)

    fun canStart(slot: Int, id: String): Boolean = rule(id).canStart(s, slot, action(id), ctx)

    fun target(slot: Int, id: String): TileIndex = rule(id).target(s, slot, action(id), ctx)

    /** One person-day of [id] with the effect [e]. */
    fun work(slot: Int, id: String, e: Float = parts.effect) = rule(id).work(s, slot, action(id), e, ctx)

    fun days(count: Int, slot: Int, id: String, e: Float = parts.effect) = repeat(count) {
        nextDay()
        work(slot, id, e)
    }

    fun stock(good: Good): Float = town.stock[good.ordinal]

    fun stock(good: Good, amount: Float) {
        town.stock[good.ordinal] = amount
    }

    /** The next day: the help gathered comes into force and counts that last one day are over. */
    fun nextDay() {
        s.tick++
        s.settlements.forEach { it.turnDay(s.tick) }
    }

    /** A material with this [fertility] and [hardness] and these deposits, painted on [tiles]. */
    fun ground(fertility: Float, hardness: Float, vararg tiles: TileIndex, deposits: Map<Deposit, Float> = emptyMap()): Int {
        val id = s.world.materials.size
        val richness = FloatArray(Deposit.entries.size)
        deposits.forEach { (deposit, value) -> richness[deposit.ordinal] = value }
        s.world.materials += Material(id, "Rock $id", 0, hardness, 0f, fertility, 0f, 0f, richness)
        tiles.forEach { s.world.material[it] = id.toByte() }
        return id
    }

    fun water(vararg tiles: TileIndex): Int {
        val id = s.world.bodies.size + 1
        s.world.bodies += WaterBody(id, "Water $id", WaterKind.RIVER, 0f, 0f, 1f, 6f)
        tiles.forEach { s.world.water[it] = id.toByte() }
        return id
    }
}
