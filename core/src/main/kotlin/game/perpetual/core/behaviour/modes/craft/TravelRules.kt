package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.knowledge.hasEach
import game.perpetual.core.knowledge.tagsInReach

/** `1 + E/2` with the best vehicle that they can use now, 1 without one. */
internal fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Float {
    val best = bestOfUsable(s, slot, ctx, parts, craftFacts(s.tree).vehicles, afloat = false) { a -> parts.effect(s, slot, a) }
    return 1 + CraftRates.SPEED_GAIN * best
}

/** `6 x E^0.5` tiles a day with the best vessel, 0 without one. */
internal fun waterSpeed(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Float {
    val vessels = craftFacts(s.tree).vessels
    val best = bestOfUsable(s, slot, ctx, parts, vessels, isAfloat(s, slot)) { a -> parts.effect(s, slot, a) }
    return CraftRates.WATER_SPEED * StrictMath.sqrt(best.toDouble()).toFloat()
}

/** The furthest that any vessel they can use now goes from land, the side of the map for no limit, 0 without one. */
internal fun waterRange(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Int {
    val facts = craftFacts(s.tree)
    return bestOfUsable(s, slot, ctx, parts, facts.vessels, isAfloat(s, slot)) { a ->
        val own = facts.range[a.index]
        if (own == Int.MAX_VALUE) s.world.side.toFloat() else own.toFloat()
    }.toInt()
}

/** On the water and not on a bridge over it. */
private fun isAfloat(s: SimState, slot: Int): Boolean {
    val t = s.humans.tile[slot]
    return !isLand(s, t) && !isSite(s, t, SiteType.BRIDGE)
}

/**
 * The greatest [value] among those of [actions] that the person can use now, 0 if there is none. It answers as `canDo` would for
 * each, but looks up what is within reach once for all of them, and not at all for one who knows none: the walker asks about
 * many people every day. What a vessel is made of is needed to set out: whoever is [afloat] goes on with what they know.
 */
private inline fun bestOfUsable(
    s: SimState,
    slot: Int,
    ctx: SimContext,
    parts: CraftParts,
    actions: IntArray,
    afloat: Boolean,
    value: (ActionDef) -> Float,
): Float {
    val h = s.humans
    var best = 0f
    var tags = 0
    var looked = false
    for (i in actions.indices) {
        val a = s.tree.actions[actions[i]]
        if (!knows(s, slot, a.givenBy)) continue
        val node = s.tree.nodes[a.givenBy]
        if (s.tick - h.bornTick[slot] < node.minAge * Limits.DAYS_PER_YEAR) continue
        if (!afloat) {
            if (h.health[slot] <= 0f || h.awayUntil[slot] > s.tick) break
            if (node.needs.isNotEmpty()) {
                if (!looked) tags = tagsInReach(s, slot, parts.reachOf(s, slot), ctx)
                looked = true
                if (!hasEach(node.needs, tags)) continue
            }
        }
        best = maxOf(best, value(a))
    }
    return best
}

/** A day of travel over water, on which one may drown. Whoever travels chooses where to. */
internal class CrossWaterRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = true

    override fun place(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex =
        if (a.serves == Purpose.TRAVEL) -1 else s.humans.tile[slot]

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        val speed = CraftRates.WATER_SPEED * StrictMath.sqrt(maxOf(0f, e).toDouble()).toFloat()
        val within = maxOf(CraftRates.LAND_DAY, StrictMath.ceil(speed.toDouble()).toInt())
        // Nobody drowns in a day that cannot have taken them over water
        if (ctx.resources.distance(ResourceTag.WATER, s.humans.tile[slot]) > within) return
        if (ctx.rng(Stream.BEHAVIOUR).chance(CraftRates.DROWNING / e)) s.humans.hurt(slot, DeathCause.ACCIDENT, DROWNS)
    }

    private companion object {
        const val DROWNS = 1000f
    }
}

/**
 * Riding and driving only take people further, which `landSpeedFactor` says. One of each settlement a day keeps up the compass and
 * the map, or a settlement that knows them would do nothing else.
 */
internal class MoveFastRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean {
        val town = townOf(s, slot)
        return town < 0 || !day.facts.isGuide[a.index] || !day.isDone(town, a.index)
    }

    override fun place(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
        if (a.serves == Purpose.TRAVEL) return -1
        val town = townOf(s, slot)
        return if (town < 0) s.humans.tile[slot] else s.settlements[town].home
    }

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        val town = townOf(s, slot)
        if (town >= 0 && day.facts.isGuide[a.index]) day.setDone(town, a.index)
    }
}
