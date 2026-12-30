package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState

/** What becomes of the food that a day of foraging gives (spec 4.3). */
internal class Gathering(private val forage: Forage, private val meals: Meals) {
    /**
     * A day of gathering, false if it gave as good as nothing. What a member finds near home is for the store; others eat it, their
     * small children first.
     */
    fun gather(s: SimState, slot: Int, day: Day, rng: Rng): Boolean {
        val h = s.humans
        val tile = h.target[slot]
        val output = outputOf(s, slot, day, physical = true)
        val group = day.groupOf[slot]
        if (group >= 0 && distance(s.world.side, h.tile[slot], day.town(group).home) <= reachOf(s, slot)) {
            val food = forage.gather(s, h.tile[slot], tile, output, Float.MAX_VALUE, rng)
            if (food < BehaviourRates.LEAST_FORAGED * output) return false
            day.town(group).stock[FOOD] += food
            meals.bring(s, slot, group, food)
            return true
        }
        val own = minOf(BehaviourRates.MOST_FOOD, needOf(s, slot, Need.HUNGER) / BehaviourRates.HUNGER_PER_FOOD)
        val food = forage.gather(s, h.tile[slot], tile, output, own + childrenWant(s, slot, day), rng)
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

    private companion object {
        val FOOD = Good.FOOD.ordinal
    }
}
