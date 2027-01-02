package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** The store, the tools and the hearth of a settlement, and how hungry its people are (spec 4.4, 4.8, 5.3). */
internal class Stores {
    fun endDay(s: SimState, day: Day, group: Int, ctx: SimContext, rng: Rng) {
        val town = day.town(group)
        spoil(s, town, day, ctx, rng)
        wearTools(town, day.adults[group])
        if (town.hearthLit) burn(s, town, day.knows(group, factsOf(s.tree).tendFire), ctx)
        town.hungryDays = if (averageHunger(s, day, group) > SettlementRates.HUNGRY) town.hungryDays + 1 else 0
    }

    private fun spoil(s: SimState, town: Settlement, day: Day, ctx: SimContext, rng: Rng) {
        val food = town.stock[FOOD]
        val kept = minOf(town.keptFood, food)
        val lostOfKept = kept * town.keptRate
        val lost = (food - kept) * SettlementRates.SPOILAGE + lostOfKept
        town.stock[FOOD] = maxOf(0f, food - lost)
        town.keptFood = minOf(kept - lostOfKept, town.stock[FOOD])
        town.spoiledFood += lost - town.spoiledFood * SettlementRates.SPOILED_FADE
        if (lost > 0f && town.spoiledFood >= SettlementRates.SPOILED_SEEN) ctx.signs.raise(town.home, Phenomenon.SPOILED_FOOD.ordinal)

        val held = town.foodDays >= SettlementRates.FERMENT_DAYS && food > 0f
        if (held && day.warmthAt(town.home) >= SettlementRates.FERMENT_WARMTH && rng.chance(SettlementRates.FERMENT_CHANCE)) {
            ctx.signs.raise(town.home, Phenomenon.FERMENTED_FOOD.ordinal)
        }
        town.foodDays = if (town.stock[FOOD] > 0f) town.foodDays + 1 else 0
    }

    private fun wearTools(town: Settlement, adults: Int) {
        town.stock[TOOLS] *= 1 - SettlementRates.TOOL_WEAR
        val each = town.stock[TOOLS] / maxOf(1, adults)
        val level = SettlementRates.TOOL_LEVEL * StrictMath.log10(1.0 + 10 * each).toFloat()
        town.toolLevel = minOf(SettlementRates.MOST_TOOL_LEVEL, level)
    }

    /**
     * A hearth takes 0.2 wood a day from the store, or what they gather for it. It goes out without fuel within reach of home, without
     * air for fire, in a flood, or when nobody is left who knows how to tend one.
     */
    private fun burn(s: SimState, town: Settlement, tended: Boolean, ctx: SimContext) {
        val fuel = town.stock[WOOD] >= SettlementRates.HEARTH_WOOD ||
            ctx.resources.distance(ResourceTag.FIRE, town.home) <= BehaviourRates.REACH_ON_FOOT
        town.hearthLit = tended && fuel && s.world.air.oxygen >= Limits.FIRE_OXYGEN && s.world.floodDays[town.home] <= 0
        if (town.hearthLit) town.stock[WOOD] = maxOf(0f, town.stock[WOOD] - SettlementRates.HEARTH_WOOD)
    }

    private fun averageHunger(s: SimState, day: Day, group: Int): Float {
        var hunger = 0f
        for (i in day.memberStart[group] until day.memberStart[group + 1]) hunger += needOf(s, day.members[i], Need.HUNGER)
        return if (day.size(group) == 0) 0f else hunger / day.size(group)
    }

    private companion object {
        val FOOD = Good.FOOD.ordinal
        val TOOLS = Good.TOOLS.ordinal
        val WOOD = Good.WOOD.ordinal
    }
}
