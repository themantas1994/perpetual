package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.world.DistanceResourceIndex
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
