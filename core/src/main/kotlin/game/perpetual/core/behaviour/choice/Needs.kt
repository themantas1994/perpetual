package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait

/**
 * How much the [p] of a person presses, from 0 to 100 (spec 4.5). What concerns their settlement and their neighbours is as it was
 * when `BehaviourSystem` began its day, or at the first question of a day on which it has not run.
 */
fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float = needOf(dayOf(s), s, slot, p, ctx)

internal fun needOf(day: Day, s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float {
    val h = s.humans
    val group = day.groupOf[slot]
    val need = when (p) {
        Purpose.FOOD -> maxOf(needOf(s, slot, Need.HUNGER), FULL - BehaviourRates.FOOD_DAYS_NEED * foodDays(day, group))

        Purpose.WATER -> {
            val thirst = needOf(s, slot, Need.THIRST)
            when {
                hasWater(day, s, slot, ctx) -> if (group >= 0 &&
                    worksWater(s, slot)
                ) {
                    maxOf(thirst, BehaviourRates.WATER_WORKS_NEED)
                } else {
                    thirst
                }

                thirst >= BehaviourRates.PRESSING_THIRST -> FULL

                else -> maxOf(thirst, BehaviourRates.NO_WATER_NEED)
            }
        }

        Purpose.WARMTH -> {
            val night = day.warmthAt(h.tile[slot]) - BehaviourRates.NIGHT_COOLING
            needOf(s, slot, Need.COLD) + if (night < BehaviourRates.COLD_NIGHT) BehaviourRates.COLD_NIGHT_NEED else 0f
        }

        Purpose.SHELTER -> {
            val home = h.home[slot]
            if (isHome(s, home)) FULL - s.world.siteCondition[home] else BehaviourRates.HOMELESS_NEED
        }

        Purpose.HEALTH -> maxOf(FULL - h.health[slot], day.careOf(s, slot))

        Purpose.SAFETY -> when {
            isInDanger(day, s, slot) -> BehaviourRates.DANGER_NEED
            group < 0 -> 0f
            else -> FULL * day.town(group).violenceRate
        }

        Purpose.TRAVEL ->
            if (group >= 0 && day.hungerOf(group) > BehaviourRates.STARVING) {
                BehaviourRates.STARVING_TRAVEL_NEED
            } else {
                BehaviourRates.CURIOUS_TRAVEL_NEED * traitOf(s, slot, Trait.CURIOSITY)
            }

        Purpose.MAKE -> {
            val tools = if (group < 0) 0f else day.town(group).stock[Good.TOOLS.ordinal]
            val adults = if (group < 0) 1 else day.adults[group]
            if (tools < adults) BehaviourRates.FEW_TOOLS_NEED else BehaviourRates.MAKE_NEED
        }

        Purpose.RECORD -> BehaviourRates.RECORD_NEED + BehaviourRates.SCRIBES_NEED * if (group < 0) 0f else day.shareOfScribes(group)

        Purpose.TEACH -> BehaviourRates.TEACH_NEED * traitOf(s, slot, Trait.SOCIABILITY) * day.neighbours.pupilsOf(s, slot, day, ctx)

        Purpose.STUDY -> BehaviourRates.STUDY_NEED * traitOf(s, slot, Trait.CURIOSITY)

        Purpose.POWER -> {
            val missing = group >= 0 && anyKnown(day.known, group * KNOWN_WORDS, factsOf(s.tree).powerNodes, 0) &&
                ctx.resources.mask(day.town(group).home, reachOf(s, slot)) and (1 shl ResourceTag.POWER.ordinal) == 0
            if (missing) BehaviourRates.POWER_NEED else 0f
        }
    }
    return need.coerceIn(0f, FULL)
}

/** Whether they can build a well or a channel or clean water: work that is worth doing beside fresh water too. */
private fun worksWater(s: SimState, slot: Int): Boolean {
    val facts = factsOf(s.tree)
    return anyKnown(s.humans.known, slot * KNOWN_WORDS, facts.modeNodes, Mode.SUPPLY_WATER.ordinal * KNOWN_WORDS) ||
        anyKnown(s.humans.known, slot * KNOWN_WORDS, facts.modeNodes, Mode.CLEAN_WATER.ordinal * KNOWN_WORDS)
}

internal fun needOf(s: SimState, slot: Int, need: Need): Float = s.humans.needs[slot * NEEDS + need.ordinal]

internal fun traitOf(s: SimState, slot: Int, trait: Trait): Float = s.humans.traits[slot * TRAITS + trait.ordinal]

/** Days that the food in the store of a [group] lasts all of its members. */
private fun foodDays(day: Day, group: Int): Float =
    if (group < 0 || day.appetite[group] <= 0f) 0f else day.town(group).stock[Good.FOOD.ordinal] / day.appetite[group]

/** Whether fresh water is near enough to fetch in passing: near this person, or near their home while they are near that (5.5). */
internal fun hasWater(day: Day, s: SimState, slot: Int, ctx: SimContext): Boolean =
    hasWaterAt(day, s.humans.tile[slot], ctx) || day.homeNear(s, slot).let { it >= 0 && hasWaterAt(day, it, ctx) }

/** Whether fresh water is within 5 tiles, a well and a channel included. */
internal fun hasWaterAt(day: Day, tile: TileIndex, ctx: SimContext): Boolean =
    ctx.resources.distance(ResourceTag.FRESH_WATER, tile) <= BehaviourRates.WATER_RANGE ||
        day.hasChannelNear(tile)

/** Whether a hungry dangerous animal or a fighter is close by. At home nobody is attacked (spec 3.4). */
internal fun isInDanger(day: Day, s: SimState, slot: Int): Boolean = day.dangers.nearestTo(s, slot) >= 0 &&
    !(isHome(s, s.humans.home[slot]) && s.humans.home[slot] == s.humans.tile[slot])

/** Whether [tile] has a home site, of whatever kind. */
internal fun isHome(s: SimState, tile: TileIndex): Boolean =
    tile >= 0 && s.world.siteType[tile] in SiteType.HUT.ordinal..SiteType.TOWER.ordinal

private const val FULL = 100f
