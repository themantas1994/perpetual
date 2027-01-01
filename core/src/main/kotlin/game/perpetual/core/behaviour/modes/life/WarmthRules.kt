package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * FIRE: the hearth of the settlement. `tendFire` brings it from a tile that burns and keeps it, `lightFire` makes one,
 * `carryFire` brings it from further off, and `light` also gives longer days. `SettlementSystem` feeds it and lets it go out.
 */
internal class FireRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement and range, a tile that burns. Fires do not start during a day. */
    private val burning = Kept(tally, Tally.RANGE_SLOTS)

    /** By settlement, 1 if fire can be carried from somewhere. */
    private val fetch = Kept(tally, 1)

    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (variant(a) == Variant.LIGHT) return town.aidToday[Aid.LIGHT.ordinal] < LifeModeRates.LIGHT_GAIN
        if (s.world.air.oxygen < Limits.FIRE_OXYGEN) return false
        return when (variant(a)) {
            // A keeper a day, which is how the craft is practised
            Variant.TEND -> !tally.isDone(s, g, a.index) && (town.hearthLit || burns(s, g, town, range(s, slot)))

            Variant.CARRY_FIRE -> !town.hearthLit && hasFuel(s, slot, town, ctx) && canFetch(s, g, town)

            else -> !town.hearthLit && s.world.floodDays[town.home].toInt() == 0 && hasFuel(s, slot, town, ctx)
        }
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        when (variant(a)) {
            Variant.LIGHT -> {
                town.raise(Aid.LIGHT, LifeModeRates.LIGHT_GAIN)
                if (s.world.air.oxygen >= Limits.FIRE_OXYGEN) light(town)
            }

            Variant.TEND -> {
                tally.setDone(s, g, a.index)
                if (burns(s, g, town, range(s, slot))) light(town)
            }

            else -> light(town)
        }
    }

    private fun light(town: Settlement) {
        if (town.hearthLit) return
        town.hearthLit = true
        // Another settlement may carry it off now
        fetch.forgetAll()
    }

    private fun burns(s: SimState, g: Int, town: Settlement, range: Int): Boolean =
        burning.find(g, tally.rangeSlot(range), { s.world.fireDays[it].toInt() != 0 }) {
            nearestTile(s.world.side, town.home, range) { s.world.fireDays[it].toInt() != 0 }
        } >= 0

    private fun hasFuel(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean =
        town.stock[Good.WOOD.ordinal] >= LifeModeRates.HEARTH_WOOD || isNear(ctx, ResourceTag.FIRE, town.home, parts.reachOf(s, slot))

    private fun isNear(ctx: SimContext, tag: ResourceTag, t: TileIndex, reach: Int): Boolean {
        val away = ctx.resources.distance(tag, t)
        // A distance of 255 also says that there is none anywhere
        return if (away < NOWHERE) away <= reach else ctx.resources.mask(t, reach) and (1 shl tag.ordinal) != 0
    }

    /** Whether a fire, or the lit hearth of another settlement, is near enough to carry home. */
    private fun canFetch(s: SimState, g: Int, town: Settlement): Boolean {
        var found = fetch.get(g)
        if (found == UNKNOWN) {
            var can = burns(s, g, town, LifeModeRates.CARRY_FIRE_RANGE)
            var i = 0
            while (!can && i < s.settlements.size) {
                val other = s.settlements[i++]
                can = other.hearthLit && tilesBetween(s.world.side, other.home, town.home) <= LifeModeRates.CARRY_FIRE_RANGE
            }
            found = if (can) 1 else 0
            fetch.put(g, 0, found)
        }
        return found == 1
    }

    private companion object {
        const val NOWHERE = 255
    }
}

/** INSULATE: clothes from hide or fibre of the store, for the worst clad first. */
internal class InsulateRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /**
     * By settlement, those who are here as a heap with the worst clad, then the lowest id, at the front. It starts out sorted,
     * which makes it one.
     */
    private val clad = tally.whoIsHere(TownList(tally))

    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (cloth(town) < LifeModeRates.CLOTH_PER_PERSON) return false
        val worst = worstClad(s, g)
        return worst >= 0 && s.humans.clothing[worst] < warmth(parts.effect(s, slot, a)) * LifeModeRates.WORN_SHARE
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val warmth = warmth(e)
        var left = (LifeModeRates.CLOTHED_PER_E * e).toInt()
        while (left > 0 && cloth(town) >= LifeModeRates.CLOTH_PER_PERSON) {
            val cold = worstClad(s, g)
            if (cold < 0 || h.clothing[cold] >= warmth * LifeModeRates.WORN_SHARE) return
            val hide = minOf(town.stock[HIDE], LifeModeRates.CLOTH_PER_PERSON)
            town.stock[HIDE] -= hide
            town.stock[FIBRE] -= LifeModeRates.CLOTH_PER_PERSON - hide
            h.clothing[cold] = warmth
            sink(s, g)
            left--
        }
    }

    /** The slot of the worst clad who is here, -1 for none. */
    private fun worstClad(s: SimState, g: Int): Int {
        clad.build(s, g) { slot ->
            val id = s.humans.id[slot]
            if (isHere(s, slot)) keyOf(sortable(s.humans.clothing[slot]), id) else TownList.LEAVE_OUT
        }
        while (clad.size(g) > 0) {
            val slot = clad.slot(s, g, 0)
            if (slot >= 0 && isHere(s, slot)) return slot
            clad.take(s, g, 0, clad.size(g) - 1)
            clad.shrink(g)
            sink(s, g)
        }
        return -1
    }

    /** Puts the one at the front of the heap where they belong now. */
    private fun sink(s: SimState, g: Int) {
        val size = clad.size(g)
        if (size == 0) return
        val id = clad.item(s, g, 0)
        val slot = clad.slot(s, g, 0)
        val worn = clothingOf(s, slot)
        var at = 0
        while (2 * at + 1 < size) {
            var child = 2 * at + 1
            var childWorn = clothingOf(s, clad.slot(s, g, child))
            if (child + 1 < size) {
                val other = clothingOf(s, clad.slot(s, g, child + 1))
                if (other < childWorn || (other == childWorn && clad.item(s, g, child + 1) < clad.item(s, g, child))) {
                    child++
                    childWorn = other
                }
            }
            if (childWorn > worn || (childWorn == worn && clad.item(s, g, child) > id)) break
            clad.take(s, g, at, child)
            at = child
        }
        clad.set(s, g, at, id, slot)
    }

    /** One who is gone sorts first, to be taken out. */
    private fun clothingOf(s: SimState, slot: Int): Float = if (slot < 0) -1f else s.humans.clothing[slot]

    private fun cloth(town: Settlement): Float = town.stock[HIDE] + town.stock[FIBRE]

    /** `0.8 x E^0.6` (spec 4.8). `StrictMath.pow` makes arrays on each call, so the power is taken by way of the logarithm. */
    private fun warmth(e: Float): Float = minOf(
        LifeModeRates.MOST_WARMTH.toDouble(),
        LifeModeRates.WARMTH_FACTOR * StrictMath.exp(LifeModeRates.WARMTH_POWER * StrictMath.log(e.toDouble())),
    ).toFloat()

    private companion object {
        val HIDE = Good.HIDE.ordinal
        val FIBRE = Good.FIBRE.ordinal
    }
}

/** A number that sorts as the float does. */
internal fun sortable(value: Float): Int {
    val bits = java.lang.Float.floatToIntBits(value)
    return if (bits < 0) bits xor Int.MAX_VALUE else bits
}
