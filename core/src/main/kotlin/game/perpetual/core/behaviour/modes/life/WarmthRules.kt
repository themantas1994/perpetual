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

/**
 * FIRE: the hearth of the settlement. `tendFire` brings it from a tile that burns and keeps it, `lightFire` makes one,
 * `carryFire` brings it from further off, and `light` also gives longer days. `SettlementSystem` feeds it and lets it go out.
 */
internal class FireRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (a.id == LIGHT) return town.aidToday[Aid.LIGHT.ordinal] < LifeModeRates.LIGHT_GAIN
        if (s.world.air.oxygen < Limits.FIRE_OXYGEN) return false
        return when (a.id) {
            // A keeper a day, which is how the craft is practised
            TEND -> !tally.isDone(s, town.id, a.index) && (town.hearthLit || burns(s, town, range(s, slot)))

            CARRY -> !town.hearthLit && hasFuel(s, slot, town, ctx) && canFetch(s, town)

            else -> !town.hearthLit && s.world.floodDays[town.home].toInt() == 0 && hasFuel(s, slot, town, ctx)
        }
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        when (a.id) {
            LIGHT -> {
                town.raise(Aid.LIGHT, LifeModeRates.LIGHT_GAIN)
                if (s.world.air.oxygen >= Limits.FIRE_OXYGEN) town.hearthLit = true
            }

            TEND -> {
                tally.setDone(s, town.id, a.index)
                if (burns(s, town, range(s, slot))) town.hearthLit = true
            }

            else -> town.hearthLit = true
        }
    }

    private fun burns(s: SimState, town: Settlement, range: Int): Boolean =
        nearestTile(s.world.side, town.home, range) { s.world.fireDays[it].toInt() != 0 } >= 0

    private fun hasFuel(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean =
        town.stock[Good.WOOD.ordinal] >= LifeModeRates.HEARTH_WOOD ||
            ctx.resources.distance(ResourceTag.FIRE, town.home) <= parts.reachOf(s, slot)

    /** Whether a fire, or the lit hearth of another settlement, is near enough to carry home. */
    private fun canFetch(s: SimState, town: Settlement): Boolean = burns(s, town, LifeModeRates.CARRY_FIRE_RANGE) ||
        s.settlements.any { it.hearthLit && tilesBetween(s.world.side, it.home, town.home) <= LifeModeRates.CARRY_FIRE_RANGE }

    private companion object {
        const val TEND = "tendFire"
        const val CARRY = "carryFire"
        const val LIGHT = "light"
    }
}

/** INSULATE: clothes from hide or fibre of the store, for the worst clad first. */
internal class InsulateRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (cloth(town) < LifeModeRates.CLOTH_PER_PERSON) return false
        val worn = warmth(parts.effect(s, slot, a)) * LifeModeRates.WORN_SHARE
        tally.forMembers(s, town.id) { if (isHere(s, it) && s.humans.clothing[it] < worn) return true }
        return false
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val warmth = warmth(e)
        val cold = ArrayList<Int>()
        tally.forMembers(s, town.id) { if (isHere(s, it) && h.clothing[it] < warmth * LifeModeRates.WORN_SHARE) cold += it }
        cold.sortWith(compareBy({ h.clothing[it] }, { h.id[it] }))
        for (i in 0 until minOf(cold.size, (LifeModeRates.CLOTHED_PER_E * e).toInt())) {
            if (cloth(town) < LifeModeRates.CLOTH_PER_PERSON) return
            val hide = minOf(town.stock[HIDE], LifeModeRates.CLOTH_PER_PERSON)
            town.stock[HIDE] -= hide
            town.stock[FIBRE] -= LifeModeRates.CLOTH_PER_PERSON - hide
            h.clothing[cold[i]] = warmth
        }
    }

    private fun cloth(town: Settlement): Float = town.stock[HIDE] + town.stock[FIBRE]

    private fun warmth(e: Float): Float = minOf(
        LifeModeRates.MOST_WARMTH.toDouble(),
        LifeModeRates.WARMTH_FACTOR * StrictMath.pow(e.toDouble(), LifeModeRates.WARMTH_POWER),
    ).toFloat()

    private companion object {
        val HIDE = Good.HIDE.ordinal
        val FIBRE = Good.FIBRE.ordinal
    }
}
