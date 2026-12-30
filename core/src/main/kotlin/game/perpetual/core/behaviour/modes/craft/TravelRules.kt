package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/** `1 + E/2` with the best vehicle that they can use now, 1 without one. */
internal fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Float {
    val vehicles = craftFacts(s.tree).vehicles
    var best = 0f
    for (i in vehicles.indices) {
        val a = s.tree.actions[vehicles[i]]
        if (!knows(s, slot, a.givenBy)) continue
        val e = parts.effect(s, slot, a)
        if (e > best && parts.canDo(s, slot, a, ctx)) best = e
    }
    return 1 + CraftRates.SPEED_GAIN * best
}

/** `6 x E^0.5` tiles a day with the best vessel, 0 without one. */
internal fun waterSpeed(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Float =
    CraftRates.WATER_SPEED * StrictMath.sqrt(parts.bestEffect(s, slot, Mode.CROSS_WATER, ctx).toDouble()).toFloat()

/** The furthest that any vessel they can use now goes from land, the side of the map for no limit, 0 without one. */
internal fun waterRange(s: SimState, slot: Int, ctx: SimContext, parts: CraftParts): Int {
    val facts = craftFacts(s.tree)
    var best = 0
    for (i in facts.vessels.indices) {
        val a = s.tree.actions[facts.vessels[i]]
        val own = facts.range[a.index]
        val range = if (own == Int.MAX_VALUE) s.world.side else own
        if (range > best && knows(s, slot, a.givenBy) && parts.canDo(s, slot, a, ctx)) best = range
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
