package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TileIndex

/** Whether each group of the node's needs has a tag within the person's reach (spec 5.5). Whether they know the node is not asked. */
fun meetsNeeds(s: SimState, slot: Int, n: TechNode, ctx: SimContext): Boolean = meetsNeeds(s, slot, n, ctx, BuiltDiscoveryParts)

internal fun meetsNeeds(s: SimState, slot: Int, n: TechNode, ctx: SimContext, parts: DiscoveryParts): Boolean =
    n.needs.isEmpty() || hasEach(n.needs, tagsInReach(s, slot, parts.reachOf(s, slot), ctx))

internal fun hasEach(needs: IntArray, tags: Int): Boolean {
    for (group in needs) if (group and tags == 0) return false
    return true
}

/** A bit for each tag within [reach] of the person, or of their settlement's home while they are near it (spec 5.5). */
internal fun tagsInReach(s: SimState, slot: Int, reach: Int, ctx: SimContext): Int {
    val here = s.humans.tile[slot]
    val tags = ctx.resources.mask(here, reach)
    val town = s.settlement(s.humans.settlement[slot]) ?: return tags
    if (town.home == here || tilesApart(s.world.side, here, town.home) > DiscoveryRates.HOME_RANGE) return tags
    return tags or ctx.resources.mask(town.home, reach)
}

internal fun tilesApart(side: Int, a: TileIndex, b: TileIndex): Int =
    maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))

/** [node] may be -1, which nobody knows. */
internal fun knowsNode(h: Humans, slot: Int, node: Int): Boolean =
    node >= 0 && h.known[slot * KNOWN_LONGS + node / Long.SIZE_BITS] and (1L shl node) != 0L

/** Longs of `Humans.known` for one person. */
internal const val KNOWN_LONGS = 6
