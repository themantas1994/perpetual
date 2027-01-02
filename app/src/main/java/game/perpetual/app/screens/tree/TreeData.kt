package game.perpetual.app.screens.tree

import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode

/** Who has a node: the living, only waiting souls and records, or nobody (spec 5.11). */
enum class Held { LIVING, REMEMBERED, NOBODY }

class NodeLine(val index: Int, val id: String, val name: String, val era: Int, val holders: Int, val held: Held)

/** An earlier node. [met] is whether the chosen person knows it, null without a person. */
class Earlier(val index: Int, val id: String, val name: String, val met: Boolean?)

class Experienced(val exposure: Exposure, val met: Boolean?)

/**
 * One of [tags] must be within reach. [near] is whether it is near the largest settlement, null when there is none; [met] whether
 * it is within the chosen person's reach.
 */
class Need(val tags: List<ResourceTag>, val near: Boolean?, val met: Boolean?)

class Holder(val id: Int, val name: String)

/** The one who was first, and the year. The name is null where the chronicle does not say. */
class FirstFound(val name: String?, val year: Int)

class Person(val id: Int, val name: String, val knows: Boolean, val oldEnough: Boolean)

/** Everything on the page of a node (spec 10.7). */
class NodePage(
    val line: NodeLine,
    val earlier: List<Earlier>,
    val anyOf: List<List<Earlier>>,
    val experiences: List<Experienced>,
    val needs: List<Need>,
    val gives: List<String>,
    val improves: List<String>,
    val minAge: Int,
    val holders: List<Holder>,
    val first: FirstFound?,
    val settlement: String?,
    val person: Person?,
    /** The ids of all actions, which an experience may name. */
    val actions: List<String>,
)

/** How many of those who know it the page names. */
const val NAMED_HOLDERS = 50

private const val KNOWN_LONGS = 6
private const val SENSES = 18

/** Where `bestSeen` and `bestHandled` hold what is not a deposit (spec 13). */
private val PROPERTIES = mapOf("hardness" to 0, "edge" to 1, "fertility" to 2, "poison" to 3, "fuel" to 4)
private const val FIRST_DEPOSIT = 5
private const val HARD_AND_EDGED = 17

private fun SimState.knows(slot: Int, node: Int): Boolean =
    humans.known[slot * KNOWN_LONGS + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

private fun LongArray.has(node: Int): Boolean =
    node / Long.SIZE_BITS < size && this[node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

/** How many living people know each node. */
private fun holderCounts(s: SimState): IntArray {
    val counts = IntArray(s.tree.nodes.size)
    val h = s.humans
    for (slot in 0 until h.count) {
        for (word in 0 until KNOWN_LONGS) {
            var bits = h.known[slot * KNOWN_LONGS + word]
            while (bits != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and bits - 1
                if (node < counts.size) counts[node]++
            }
        }
    }
    return counts
}

private fun remembered(s: SimState, node: Int): Boolean =
    s.records.any { it.node == node } || s.souls.any { it.waitingSince >= 0 && it.known.has(node) }

private fun lineOf(s: SimState, node: TechNode, holders: Int): NodeLine {
    val held = when {
        holders > 0 -> Held.LIVING
        remembered(s, node.index) -> Held.REMEMBERED
        else -> Held.NOBODY
    }
    return NodeLine(node.index, node.id, node.name, node.era, holders, held)
}

/** Every node, in the order of the data file. */
fun readTree(s: SimState): List<NodeLine> {
    val counts = holderCounts(s)
    return s.tree.nodes.map { lineOf(s, it, counts[it.index]) }
}

/** The page of [index]; [human] is the person whose ✓ and ✗ are shown. Null for a node that the tree does not have. */
fun readNode(s: SimState, ctx: SimContext, index: Int, human: Int? = null): NodePage? {
    val node = s.tree.nodes.getOrNull(index) ?: return null
    val h = s.humans
    val slot = human?.let { h.slotOf(it) }?.takeIf { it >= 0 }
    fun earlier(i: Int) = s.tree.nodes[i].let { Earlier(i, it.id, it.name, slot?.let { p -> s.knows(p, i) }) }

    val members = IntArray(s.settlements.size)
    for (p in 0 until h.count) {
        val town = s.settlements.binarySearchBy(h.settlement[p]) { it.id }
        if (town >= 0) members[town]++
    }
    var largest = -1
    for (i in members.indices) if (members[i] > 0 && (largest < 0 || members[i] > members[largest])) largest = i
    val town = s.settlements.getOrNull(largest)
    val reach = Reach(s)
    // The best reach of any member, which is what the settlement can bring home
    var townReach = 0
    if (town != null) for (p in 0 until h.count) if (h.settlement[p] == town.id) townReach = maxOf(townReach, reach.of(p))
    val nearTown = town?.let { ctx.resources.mask(it.home, townReach) }
    val inReach = slot?.let { tagsInReach(s, ctx, it, reach.of(it)) }

    val holders = ArrayList<Holder>()
    var count = 0
    for (p in 0 until h.count) {
        if (!s.knows(p, index)) continue
        count++
        if (holders.size < NAMED_HOLDERS) holders += Holder(h.id[p], h.name[p].orEmpty())
    }

    return NodePage(
        line = lineOf(s, node, count),
        earlier = node.knowledge.map(::earlier),
        anyOf = node.knowledgeAny.map { group -> group.map(::earlier) },
        experiences = node.exposure.map { Experienced(it, slot?.let { p -> met(s, p, it) }) },
        needs = node.needs.map { mask ->
            val tags = ResourceTag.entries.filter { mask and (1 shl it.ordinal) != 0 }
            Need(tags, nearTown?.let { it and mask != 0 }, inReach?.let { it and mask != 0 })
        },
        gives = node.gives.map { s.tree.actions[it].id },
        improves = node.improves.map { s.tree.actions[it].id },
        minAge = node.minAge,
        holders = holders,
        first = firstFound(s, node),
        settlement = town?.name,
        person = slot?.let {
            Person(human, h.name[it].orEmpty(), s.knows(it, index), s.tick - h.bornTick[it] >= node.minAge * Limits.DAYS_PER_YEAR)
        },
        actions = s.tree.actions.map { it.id },
    )
}

private fun firstFound(s: SimState, node: TechNode): FirstFound? {
    val entry = s.chronicle.firstOrNull {
        (it.kind == EventKind.DISCOVERY || it.kind == EventKind.GIFT) && it.tag == node.id
    }
    if (entry != null) return FirstFound(entry.actorName, yearOf(entry.tick))
    val tick = s.firstKnown.getOrElse(node.index) { -1 }
    return if (tick < 0) null else FirstFound(null, yearOf(tick))
}

/** How far the people of [s] bring things from (spec 4.5): the best that a person knows counts. */
private class Reach(private val s: SimState) {
    private val further = listOf("jet-engine" to s.world.side, "railway" to 60, "keel-ship" to 25, "wheel" to 10)
        .mapNotNull { (id, tiles) -> s.tree.nodes.firstOrNull { it.id == id }?.let { it.index to tiles } }

    fun of(slot: Int): Int = further.firstOrNull { s.knows(slot, it.first) }?.second ?: ON_FOOT

    private companion object {
        const val ON_FOOT = 5
    }
}

/** A bit for each tag within the person's reach of their tile, or of their settlement's home within 5 tiles of it (spec 5.5). */
private fun tagsInReach(s: SimState, ctx: SimContext, slot: Int, reach: Int): Int {
    val here = s.humans.tile[slot]
    val tags = ctx.resources.mask(here, reach)
    val town = s.settlement(s.humans.settlement[slot]) ?: return tags
    val side = s.world.side
    val apart = maxOf(kotlin.math.abs(here % side - town.home % side), kotlin.math.abs(here / side - town.home / side))
    return if (apart > 5) tags else tags or ctx.resources.mask(town.home, reach)
}

/** Whether the person has met this exposure (spec 5.2). */
private fun met(s: SimState, slot: Int, exposure: Exposure): Boolean {
    val h = s.humans
    fun best(handled: Boolean, at: Int): Int {
        val inHand = h.bestHandled[slot * SENSES + at].toInt() and 0xFF
        // What was handled was seen as well
        return if (handled) inHand else maxOf(inHand, h.bestSeen[slot * SENSES + at].toInt() and 0xFF)
    }
    fun tenths(value: Float) = kotlin.math.round(value * 10).toInt()
    return when (exposure) {
        is Exposure.PhenomenonSeen -> h.phenomena[slot] and (1L shl exposure.index) != 0L

        is Exposure.Experience -> {
            val inDays = exposure.index == Counter.GROUP_YEARS.ordinal || exposure.index == Counter.CROWDED_LIVING.ordinal
            val asked = if (inDays) exposure.atLeast * Limits.DAYS_PER_YEAR else exposure.atLeast
            h.experience[slot * Counter.entries.size + exposure.index] >= asked
        }

        is Exposure.Did -> h.did[slot * (Instinct.entries.size + s.tree.actions.size) + exposure.index] >= exposure.atLeast

        is Exposure.MaterialSeen -> {
            val each = exposure.min.all { (property, least) ->
                PROPERTIES[property]?.let { best(exposure.handled, it) >= tenths(least) } == true
            }
            val hard = exposure.min["hardness"]
            val edge = exposure.min["edge"]
            // Both in one material, not each in another
            each && (hard == null || edge == null || best(exposure.handled, HARD_AND_EDGED) >= tenths(minOf(hard, edge)))
        }

        is Exposure.DepositSeen -> exposure.anyOf.any { d: Deposit ->
            best(exposure.handled, FIRST_DEPOSIT + d.ordinal) >=
                tenths(exposure.min)
        }
    }
}
