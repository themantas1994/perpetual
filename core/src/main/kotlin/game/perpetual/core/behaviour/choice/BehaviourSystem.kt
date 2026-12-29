package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/** What one [Mode] of action does. [work] gets the effect of spec 4.6 as `e`. */
interface ModeRule {
    fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean

    fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext)

    /** Where to work, -1 if there is nothing to do. */
    fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex
}

/**
 * One day of everyone's life: they eat, drink, choose what to do, go there and do it (spec 4.3 to 4.7). The rules of the modes say
 * what work does; this says who works at what, where, and how much of a day's work they manage.
 *
 * `Humans.doing` keeps what a person did yesterday until their turn comes.
 */
class BehaviourSystem internal constructor(modes: Map<Mode, ModeRule>, private val parts: OtherParts) : SimSystem {
    constructor(modes: Map<Mode, ModeRule>) : this(modes, BuiltParts)

    override val name: String = "behaviour"

    private val rules: Array<ModeRule?> = Array(Mode.entries.size) { modes[Mode.entries[it]] }
    private val walker = Walker(parts)
    private val forage = Forage()
    private val meals = Meals(parts)
    private val drinking = Drinking()
    private val upkeep = Upkeep()
    private val chooser = Chooser(rules, parts, walker, forage)

    /** Whether the person at hand made their plan today. */
    private var planned = false

    override fun update(state: SimState, ctx: SimContext) {
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val day = ownDay()
        day.read(state)
        walker.beginDay(state)
        forage.beginDay(state, day.groups)
        meals.beginDay(state, day)
        drinking.beginDay(state)
        upkeep.beginDay(state, day.groups)

        meals.nurse(state, day, rng)
        meals.morning(state, day)
        for (slot in 0 until state.humans.count) live(state, slot, day, ctx, rng)
        carryInfants(state)
        meals.evening(state, day)
    }

    private fun live(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        h.doing[slot] = -1
        if (!isHere(s, slot)) return
        val years = ageDays(s, slot) / Limits.DAYS_PER_YEAR
        if (years >= BehaviourRates.CARRIED_YEARS) {
            val from = h.tile[slot]
            drinking.drink(s, slot, day, ctx)
            if (h.health[slot] <= 0) return
            when {
                isOnFireOrFlood(s, from) -> {
                    walker.escape(s, slot, ctx)
                    h.purpose[slot] = -1
                    finish(s, slot, Instinct.FLEE)
                }

                isInWater(s, from) && !walker.canSail(s, slot, ctx) -> {
                    walker.swim(s, slot)
                    h.purpose[slot] = -1
                    finish(s, slot, Instinct.MOVE)
                }

                years < BehaviourRates.WORK_AGE -> child(s, slot, day, ctx, rng)

                else -> grownDay(s, slot, day, ctx, rng)
            }
            if (h.tile[slot] != from) {
                count(s, slot, Instinct.MOVE.ordinal)
                parts.lookAround(s, slot)
            }
        }
        // Wearing hides is not a day's work: it counts for anyone clothed (spec 5.3)
        val hides = factsOf(s.tree).wearHides
        if (hides >= 0 && h.clothing[slot] > 0f) count(s, slot, Instinct.entries.size + hides)
    }

    private fun grownDay(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        planned = false
        if (mustPlan(s, slot, day)) makePlan(s, slot, day, ctx, rng)
        act(s, slot, day, ctx, rng)
    }

    private fun makePlan(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        chooser.plan(s, slot, day, ctx, rng)
        planned = true
    }

    /** Every third day, or at once if they have no plan, are in danger, or have a pressing need that the plan does not serve. */
    private fun mustPlan(s: SimState, slot: Int, day: Day): Boolean {
        val h = s.humans
        val purpose = h.purpose[slot].toInt()
        if (purpose < 0) return true
        if (purpose != Purpose.SAFETY.ordinal && isInDanger(day, s, slot)) return true
        if (purpose != Purpose.FOOD.ordinal && needOf(s, slot, Need.HUNGER) >= BehaviourRates.PRESSING) return true
        if (purpose != Purpose.WATER.ordinal && needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST) return true
        val warms = purpose == Purpose.WARMTH.ordinal || purpose == Purpose.SHELTER.ordinal
        if (!warms && needOf(s, slot, Need.COLD) >= BehaviourRates.PRESSING) return true
        if (slot % BehaviourRates.PLAN_EVERY != s.tick % BehaviourRates.PLAN_EVERY) return false
        // Nobody would ever get far if they thought better of each journey on its third day
        val travelling = purpose == Purpose.TRAVEL.ordinal && h.target[slot] >= 0 && !walker.isThere(s, slot, h.target[slot])
        return !travelling
    }

    /** Where they stand to work: on the target, or for foraging within 3 tiles of it (spec 4.3) and if they can within 5 of home. */
    private fun workplace(s: SimState, slot: Int, day: Day): TileIndex {
        val h = s.humans
        val target = h.target[slot]
        if (target < 0 || h.purpose[slot].toInt() != Purpose.FOOD.ordinal || h.action[slot] >= 0) return target
        val group = day.groupOf[slot]
        return if (group < 0) target else forage.standFor(s, target, h.tile[slot], day.town(group).home)
    }

    private fun isHomeward(s: SimState, slot: Int, target: TileIndex, day: Day): Boolean {
        val group = day.groupOf[slot]
        return group >= 0 && target == day.town(group).home && s.humans.purpose[slot].toInt() == Purpose.TRAVEL.ordinal
    }

    /** How near they have to come to where they work. The tile that [workplace] finds for a forager is the right one already. */
    private fun workRange(s: SimState, slot: Int, workplace: TileIndex): Int {
        val h = s.humans
        val forages = h.purpose[slot].toInt() == Purpose.FOOD.ordinal && h.action[slot] < 0
        return if (forages && workplace == h.target[slot]) BehaviourRates.FORAGE_RANGE else 0
    }

    private fun act(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        if (h.purpose[slot].toInt() == Purpose.SAFETY.ordinal && h.action[slot] < 0) {
            flee(s, slot, day, ctx, rng)
            return
        }
        val target = workplace(s, slot, day)
        val within = workRange(s, slot, target)
        if (target >= 0 && !walker.isThere(s, slot, target, within)) {
            when (walker.go(s, slot, target, ctx, within, isHomeward(s, slot, target, day))) {
                Walker.Outcome.LOST -> {
                    h.purpose[slot] = -1
                    if (!planned) {
                        makePlan(s, slot, day, ctx, rng)
                        act(s, slot, day, ctx, rng)
                    }
                    return
                }

                Walker.Outcome.ON_THE_WAY -> {
                    if (h.purpose[slot].toInt() == Purpose.WATER.ordinal) drinking.drink(s, slot, day, ctx)
                    travel(s, slot, day, ctx)
                    return
                }

                Walker.Outcome.ARRIVED -> {
                    if (h.purpose[slot].toInt() == Purpose.TRAVEL.ordinal) tellJourney(s, slot, ctx)
                    if (walker.crossedWater) {
                        travel(s, slot, day, ctx)
                        return
                    }
                }
            }
        }
        val action = h.action[slot].toInt()
        if (action >= 0) work(s, slot, s.tree.actions[action], day, ctx, rng) else follow(s, slot, day, ctx, rng)
    }

    // ---- Work

    private fun work(s: SimState, slot: Int, a: ActionDef, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        // A plan of today has just been checked, unless they have walked since
        if (!chooser.canStart(s, slot, a, day, ctx)) {
            h.purpose[slot] = -1
            if (planned) return
            makePlan(s, slot, day, ctx, rng)
            act(s, slot, day, ctx, rng)
            return
        }
        val e = doWork(s, slot, a, day, ctx)
        if (a.serves == Purpose.MAKE || a.serves == Purpose.SHELTER) upkeep.mend(s, slot, day, BehaviourRates.REPAIR * e, rng)
        // A journey by boat or cart is over where it leads. Other work goes on until the next plan
        if (isJourney(a)) h.purpose[slot] = -1
        h.workLeft[slot] = maxOf(0f, h.workLeft[slot] - 1)
    }

    /** One day of [a], and what follows from it for the person. Returns the effect that the day had. */
    private fun doWork(s: SimState, slot: Int, a: ActionDef, day: Day, ctx: SimContext): Float {
        val e = chooser.effectOf(s, slot, a, day) * outputOf(s, slot, day, isPhysical(a.mode))
        val group = day.groupOf[slot]
        val before = if (group < 0) 0f else day.town(group).stock[FOOD]
        checkNotNull(rules[a.mode.ordinal]).work(s, slot, a, e, ctx)
        if (group >= 0) {
            val brought = day.town(group).stock[FOOD] - before
            if (brought > 0f) meals.bring(s, slot, group, brought)
        }
        val index = Instinct.entries.size + a.index
        s.humans.doing[slot] = index.toShort()
        if (a.index != factsOf(s.tree).wearHides) count(s, slot, index)
        parts.practise(s, slot, a.givenBy, 1f)
        for (node in factsOf(s.tree).improverList[a.index]) if (knows(s.humans, slot, node)) parts.practise(s, slot, node, HALF_A_DAY)
        return e
    }

    /** A day on the way. The boat or the cart that brought them on is the work of that day, and without one it is walking. */
    private fun travel(s: SimState, slot: Int, day: Day, ctx: SimContext) {
        val mode = when {
            walker.crossedWater -> Mode.CROSS_WATER
            walker.rides -> Mode.MOVE_FAST
            else -> null
        }
        val action = if (mode == null || rules[mode.ordinal] == null) -1 else bestAction(s, slot, mode, ctx)
        if (action >= 0) doWork(s, slot, s.tree.actions[action], day, ctx) else s.humans.doing[slot] = Instinct.MOVE.ordinal.toShort()
    }

    private fun isJourney(a: ActionDef): Boolean = a.serves == Purpose.TRAVEL && (a.mode == Mode.CROSS_WATER || a.mode == Mode.MOVE_FAST)

    private fun tellJourney(s: SimState, slot: Int, ctx: SimContext) {
        val h = s.humans
        val town = s.settlement(h.settlement[slot]) ?: return
        if (distance(s.world.side, town.home, h.tile[slot]) <= BehaviourRates.JOURNEY) return
        ctx.events += SimEvent(s.tick, EventKind.JOURNEY, actor = h.id[slot], tile = h.tile[slot], actorName = h.name[slot])
    }

    // ---- Instincts

    /** The instinct of a plan that has no action, done where they are. */
    private fun follow(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val instinct = when (Purpose.entries[h.purpose[slot].toInt()]) {
            Purpose.FOOD -> {
                if (!gather(s, slot, day, rng)) {
                    h.purpose[slot] = -1
                    if (!planned) {
                        makePlan(s, slot, day, ctx, rng)
                        act(s, slot, day, ctx, rng)
                        return
                    }
                }
                Instinct.EAT
            }

            Purpose.WATER -> {
                drinking.drink(s, slot, day, ctx)
                h.purpose[slot] = -1
                Instinct.DRINK
            }

            Purpose.WARMTH, Purpose.SHELTER -> Instinct.SHELTER_NATURAL

            // They have arrived, which was all they wanted
            Purpose.TRAVEL -> {
                h.purpose[slot] = -1
                Instinct.MOVE
            }

            Purpose.TEACH -> Instinct.CALL_OUT

            Purpose.MAKE, Purpose.STUDY -> Instinct.IMITATE

            Purpose.HEALTH, Purpose.SAFETY, Purpose.RECORD, Purpose.POWER -> if (isAlone(
                    s,
                    slot,
                    day,
                )
            ) {
                Instinct.CALL_OUT
            } else {
                Instinct.SLEEP
            }
        }
        h.workLeft[slot] = maxOf(0f, h.workLeft[slot] - 1)
        finish(s, slot, instinct)
    }

    private fun isAlone(s: SimState, slot: Int, day: Day): Boolean = s.humans.health[slot] >= FULL &&
        needOf(s, slot, Need.SOCIAL) >= BehaviourRates.PRESSING &&
        !day.hasCompany(s.humans.tile[slot], slot)

    /** What the day was spent on. Eating, drinking and walking are counted where they happen, as they also happen beside other work. */
    private fun finish(s: SimState, slot: Int, instinct: Instinct) {
        s.humans.doing[slot] = instinct.ordinal.toShort()
        val counted = instinct == Instinct.EAT || instinct == Instinct.DRINK || instinct == Instinct.MOVE
        if (!counted) count(s, slot, instinct.ordinal)
    }

    /** Home if that is within a day, else away from the danger, else they face it. Tomorrow they look again. */
    private fun flee(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val danger = day.dangerNear(s, slot)
        h.purpose[slot] = -1
        if (danger < 0) {
            if (planned) return
            makePlan(s, slot, day, ctx, rng)
            act(s, slot, day, ctx, rng)
            return
        }
        val home = h.home[slot]
        val fled = if (isHome(s, home) && walker.canReachToday(s, slot, home, ctx)) {
            walker.go(s, slot, home, ctx)
            true
        } else {
            walker.fleeFrom(s, slot, danger, ctx)
        }
        finish(s, slot, if (fled) Instinct.FLEE else Instinct.FIGHT_BODY)
    }

    /** A day of gathering. What a member finds near home is for the store; others eat it, their small children first. */
    private fun gather(s: SimState, slot: Int, day: Day, rng: Rng): Boolean {
        val h = s.humans
        val tile = h.target[slot]
        val output = outputOf(s, slot, day, physical = true)
        val group = day.groupOf[slot]
        if (group >= 0 && distance(s.world.side, h.tile[slot], day.town(group).home) <= reachOf(s, slot)) {
            val food = forage.gather(s, tile, output, Float.MAX_VALUE, rng)
            if (food < BehaviourRates.LEAST_FORAGED * output) return false
            day.town(group).stock[FOOD] += food
            meals.bring(s, slot, group, food)
            return true
        }
        val own = minOf(BehaviourRates.MOST_FOOD, needOf(s, slot, Need.HUNGER) / BehaviourRates.HUNGER_PER_FOOD)
        val food = forage.gather(s, tile, output, own + childrenWant(s, slot, day), rng)
        val left = feedChildren(s, slot, day, food)
        if (left > 0f) meals.eat(s, slot, left)
        return food >= minOf(own, BehaviourRates.LEAST_FORAGED * output)
    }

    private fun childrenWant(s: SimState, slot: Int, day: Day): Float {
        var food = 0f
        var child = day.firstChild[slot]
        while (child >= 0) {
            food += childWants(s, slot, child)
            child = day.nextChild[child]
        }
        return food
    }

    /** Food for a child too young to look for its own, if it is with its mother and there is no store to feed it. */
    private fun childWants(s: SimState, mother: Int, child: Int): Float {
        val h = s.humans
        val years = ageDays(s, child) / Limits.DAYS_PER_YEAR
        if (years !in BehaviourRates.CARRIED_YEARS until BehaviourRates.WORK_AGE || !isHere(s, child)) return 0f
        if (distance(s.world.side, h.tile[mother], h.tile[child]) > BehaviourRates.FORAGE_RANGE) return 0f
        val rations = minOf(BehaviourRates.MOST_FOOD, needOf(s, child, Need.HUNGER) / BehaviourRates.HUNGER_PER_FOOD)
        return rations * portion(ageDays(s, child))
    }

    private fun feedChildren(s: SimState, slot: Int, day: Day, food: Float): Float {
        var left = food
        var child = day.firstChild[slot]
        while (child >= 0 && left > 0f) {
            val share = minOf(left, childWants(s, slot, child))
            if (share > 0f) meals.eat(s, child, share / portion(ageDays(s, child)))
            left -= share
            child = day.nextChild[child]
        }
        return left
    }

    // ---- Children

    /** From 2 to 5 they stay with their mother, or at home if she is gone, and may teach what they can say. */
    private fun child(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        if (anyKnown(h.known, slot * KNOWN_WORDS, factsOf(s.tree).infantNodes, 0)) {
            planned = slot % BehaviourRates.PLAN_EVERY == s.tick % BehaviourRates.PLAN_EVERY || h.purpose[slot] < 0
            if (planned) chooser.planInfant(s, slot, day, ctx, rng)
            if (h.action[slot] >= 0) {
                val a = s.tree.actions[h.action[slot].toInt()]
                if (walker.isThere(s, slot, h.target[slot]) && chooser.canStart(s, slot, a, day, ctx)) {
                    doWork(s, slot, a, day, ctx)
                    return
                }
            }
        }
        val mother = h.slotOf(h.mother[slot])
        val place = when {
            mother >= 0 && isHere(s, mother) && h.settlement[mother] == h.settlement[slot] -> h.tile[mother]
            day.groupOf[slot] >= 0 -> day.town(day.groupOf[slot]).home
            else -> return
        }
        if (distance(s.world.side, h.tile[slot], place) <= BehaviourRates.CHILD_FOLLOWS) return
        if (walker.go(s, slot, place, ctx, isHome = true) != Walker.Outcome.LOST) finish(s, slot, Instinct.MOVE)
    }

    /** At the end of the day an infant is where the woman is who feeds it. */
    private fun carryInfants(s: SimState) {
        val h = s.humans
        for (slot in 0 until h.count) {
            val nurse = meals.nurseOf[slot]
            if (nurse < 0 || h.tile[slot] == h.tile[nurse] || !isHere(s, slot)) continue
            h.tile[slot] = h.tile[nurse]
            parts.lookAround(s, slot)
        }
    }

    private fun isOnFireOrFlood(s: SimState, t: TileIndex): Boolean = s.world.fireDays[t] > 0 || s.world.floodDays[t] > 0

    private companion object {
        val FOOD = Good.FOOD.ordinal
        const val FULL = 100f
        const val HALF_A_DAY = 0.5f
    }
}
