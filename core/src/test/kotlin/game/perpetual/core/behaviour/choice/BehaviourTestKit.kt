package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.build
import kotlin.math.abs
import kotlin.math.max

/** The tech tree of the game. */
val shippedTree: TechTree by lazy {
    TreeLoader.load(TreeLoader::class.java.getResource("/tech-tree.json")!!.readText())
}

const val YEAR = 365

fun action(id: String): ActionDef = shippedTree.action(id)

/** What `Humans.doing` holds for a day of this action. */
fun day(id: String): Int = Instinct.entries.size + action(id).index

fun day(instinct: Instinct): Int = instinct.ordinal

fun Humans.learn(slot: Int, vararg nodes: String, skill: Int = 0) {
    for (id in nodes) {
        val node = shippedTree.node(id).index
        val word = slot * 6 + node / 64
        known[word] = known[word] or (1L shl (node % 64))
        this.skill[slot * shippedTree.nodes.size + node] = skill.toByte()
    }
}

/** Makes them know what gives each of these [actions], and nothing that comes before it. */
fun Humans.learnTo(slot: Int, vararg actions: String, skill: Int = 0) =
    learn(slot, *actions.map { shippedTree.nodes[action(it).givenBy].id }.toTypedArray(), skill = skill)

fun Humans.need(slot: Int, need: Need): Float = needs[slot * 5 + need.ordinal]

fun Humans.need(slot: Int, need: Need, value: Float) {
    needs[slot * 5 + need.ordinal] = value
}

fun Humans.trait(slot: Int, trait: Trait, value: Float) {
    traits[slot * 8 + trait.ordinal] = value
}

fun Humans.did(slot: Int, index: Int): Int = did[slot * (did.size / id.size) + index].toInt()

fun Humans.age(slot: Int, years: Float, tick: Int = 0) {
    bornTick[slot] = tick - (years * YEAR).toInt()
}

/** A state with the game's own tech tree. */
fun peopleState(side: Int = 32, patch: SimState.() -> Unit = {}): SimState = makeState(side, shippedTree, patch)

/** Adds a person and returns the slot. */
fun SimState.person(tile: TileIndex, town: Settlement? = null, patch: Humans.(Int) -> Unit = {}): Int {
    val id = makeHuman { slot ->
        this.tile[slot] = tile
        settlement[slot] = town?.id ?: -1
        patch(slot)
    }
    return humans.slotOf(id)
}

fun SimState.town(home: TileIndex, food: Float = 0f): Settlement {
    val stock = FloatArray(Good.entries.size)
    stock[Good.FOOD.ordinal] = food
    return Settlement(nextId++, "Town", home, 0, -1, 0, 0, stock, false, 0f, 0f).also { settlements += it }
}

fun apart(s: SimState, a: TileIndex, b: TileIndex): Int {
    val side = s.world.side
    return max(abs(a % side - b % side), abs(a / side - b / side))
}

/** A context whose resources are those of the map, as they are when it is made. */
class MapContext(val fake: FakeContext, override val resources: ResourceIndex) : SimContext by fake

fun SimState.mapContext(seed: Long = 1): MapContext = MapContext(makeContext(seed, this), DistanceResourceIndex().also { it.rebuild(this) })

/** A mode whose work a test decides and which remembers who did what. */
class FakeRule(
    var can: (SimState, Int) -> Boolean = { _, _ -> true },
    var where: (SimState, Int) -> TileIndex = { s, slot -> s.humans.tile[slot] },
    var does: (SimState, Int, ActionDef, Float) -> Unit = { _, _, _, _ -> },
    private val remembers: Boolean = true,
    /** The food that a day brings, and what it brings later. */
    var brings: Pair<Float, Float> = 0f to 0f,
) : ModeRule {
    class Worked(val tick: Int, val slot: Int, val action: String, val e: Float, val tile: TileIndex)

    val worked = ArrayList<Worked>()

    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = can(s, slot)

    override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex = where(s, slot)

    override fun food(s: SimState, slot: Int, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float =
        brings.first + if (later) brings.second else 0f

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        if (remembers) worked += Worked(s.tick, slot, a.id, e, s.humans.tile[slot])
        does(s, slot, a, e)
    }
}

/** The parts of the game that other assignments build. */
internal class FakeOthers : OtherParts {
    val practised = ArrayList<Triple<Int, Int, Float>>()
    val looked = ArrayList<Int>()
    val feelings = HashMap<TileIndex, Float>()
    val bonded = ArrayList<Triple<Int, Int, Float>>()
    var dream: TileIndex = -1
    var landSpeed = 1f
    var waterSpeed = 0f
    var waterRange = 3
    var names = 0

    override fun practise(s: SimState, slot: Int, node: Int, days: Float) {
        practised += Triple(slot, node, days)
    }

    override fun lookAround(s: SimState, slot: Int) {
        looked += slot
    }

    override fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float = feelings[tile] ?: 0f

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) {
        bonded += Triple(a, b, by)
    }

    override fun dreamHome(s: SimState, human: Int): TileIndex = dream

    override fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float = landSpeed

    override fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float = waterSpeed

    override fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int = waterRange

    override fun makeName(rng: Rng, taken: (String) -> Boolean): String {
        var name: String
        do name = "Place ${++names}" while (taken(name))
        return name
    }
}

/** Parts that do nothing and remember nothing, for measuring. */
internal class SilentParts : OtherParts by FakeOthers() {
    override fun practise(s: SimState, slot: Int, node: Int, days: Float) = Unit

    override fun lookAround(s: SimState, slot: Int) = Unit

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = Unit
}

/** People alone, with fakes for everything others build. Give [rules] by the mode they are for. */
internal class Village(val s: SimState, vararg rules: Pair<Mode, FakeRule>, val ctx: SimContext = s.mapContext()) {
    val parts = FakeOthers()
    val rules = rules.toMap()
    val behaviour = BehaviourSystem(this.rules, parts)

    /** One day of choosing, as `Simulation.step` would run it. Nobody's needs rise unless [each] does that. */
    fun days(count: Int = 1, each: (SimState) -> Unit = {}) = repeat(count) {
        behaviour.update(s, ctx)
        each(s)
        s.tick++
    }

    fun rule(mode: Mode): FakeRule = rules.getValue(mode)
}

/** Sets what they are about to do. A slot plans anew only when `slot % 3 == tick % 3`, so start at tick 1 with slot 0. */
fun Humans.busy(slot: Int, purpose: Purpose, action: String? = null, target: TileIndex) {
    this.purpose[slot] = purpose.ordinal.toByte()
    this.action[slot] = action?.let { action(it).index.toShort() } ?: -1
    this.target[slot] = target
}

/** Purposes a person is content with, so that a test can look at the others: a home, a full store, water and health. */
fun SimState.contentTown(home: TileIndex, food: Float = 10_000f): Settlement {
    build(SiteType.HOUSE, home)
    return town(home, food).also { it.stock[Good.TOOLS.ordinal] = 1_000f }
}
