package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.humans.mindAt

/**
 * Eating from the store and nursing (spec 4.3, 4.4). A store that has enough for all feeds them in the morning. If it has not, they
 * wait for what the day brings and share that in the evening: children first, then the finder, then the others by their bond with
 * the finder.
 */
internal class Meals(private val parts: OtherParts) {
    /** By slot: whether they have eaten from the store today, and who carries and feeds an infant (-1 nobody). */
    private var fed = BooleanArray(0)
    var nurseOf = IntArray(0)
        private set

    /** By slot, during one shared meal: the bond with the finder. */
    private var closeness = FloatArray(0)
    private var turns = LongArray(0)

    /** By group: who brought the most food today, and how much. */
    private var finder = IntArray(0)
    private var found = FloatArray(0)

    /** By group: the place among its members of the woman who last fed somebody else's child. */
    private var nurseTurn = IntArray(0)

    fun beginDay(s: SimState, day: Day) {
        val people = s.humans.count
        if (fed.size < people) {
            val room = day.groupOf.size
            fed = BooleanArray(room)
            nurseOf = IntArray(room)
            closeness = FloatArray(room)
            turns = LongArray(room)
        }
        fed.fill(false, 0, people)
        nurseOf.fill(-1, 0, people)
        if (finder.size < day.groups) {
            finder = IntArray(day.groups * 2)
            found = FloatArray(day.groups * 2)
            nurseTurn = IntArray(day.groups * 2)
        }
        finder.fill(-1, 0, day.groups)
        found.fill(0f, 0, day.groups)
        nurseTurn.fill(0, 0, day.groups)
    }

    /** A person's work has put [food] into the store. It pays off what they have eaten of others' (spec 5.4). */
    fun bring(s: SimState, slot: Int, group: Int, food: Float) {
        s.humans.foodDebt[slot] = maxOf(0f, s.humans.foodDebt[slot] - food)
        if (food > found[group]) {
            found[group] = food
            finder[group] = slot
        }
    }

    fun morning(s: SimState, day: Day) {
        for (g in 0 until day.groups) {
            val wanted = wantedBy(s, day, g)
            if (wanted > 0f && day.town(g).stock[FOOD] >= wanted) feedAll(s, day, g)
        }
    }

    fun evening(s: SimState, day: Day) {
        for (g in 0 until day.groups) {
            val wanted = wantedBy(s, day, g)
            if (wanted <= 0f || day.town(g).stock[FOOD] <= 0f) continue
            val famine = day.hungerOf(g) > BehaviourRates.STARVING
            val neediest = share(s, day, g)
            if (famine && neediest >= 0) parts.changeBond(s, s.humans.id[finder[g]], s.humans.id[neediest], BehaviourRates.FAMINE_BOND)
        }
    }

    /** The food that all who can eat from this store today still want. */
    private fun wantedBy(s: SimState, day: Day, g: Int): Float {
        val gain = mealGain(day, g)
        var wanted = 0f
        for (i in day.memberStart[g] until day.memberStart[g + 1]) wanted += wants(s, day.town(g), day.members[i], gain)
        return wanted
    }

    private fun feedAll(s: SimState, day: Day, g: Int) {
        val gain = mealGain(day, g)
        for (i in day.memberStart[g] until day.memberStart[g + 1]) {
            val slot = day.members[i]
            feed(s, day.town(g), slot, wants(s, day.town(g), slot, gain), gain)
        }
    }

    /** Shares what there is. Returns the first who got some of what somebody else found, -1 for nobody. */
    private fun share(s: SimState, day: Day, g: Int): Int {
        val town = day.town(g)
        val gain = mealGain(day, g)
        val finder = finder[g]
        noteBonds(s, finder, 1f)
        var hungry = 0
        for (i in day.memberStart[g] until day.memberStart[g + 1]) {
            val slot = day.members[i]
            if (wants(s, town, slot, gain) > 0f) turns[hungry++] = turnOf(s, slot, finder)
        }
        noteBonds(s, finder, 0f)
        turns.sort(0, hungry)
        var neediest = -1
        for (i in hungry - 1 downTo 0) {
            if (town.stock[FOOD] <= 0f) break
            val slot = Limits.MAX_HUMANS - (turns[i] and SLOT_BITS).toInt()
            feed(s, town, slot, minOf(town.stock[FOOD], wants(s, town, slot, gain)), gain)
            if (neediest < 0 && finder >= 0 && slot != finder) neediest = slot
        }
        return neediest
    }

    /** Sets [closeness] of everyone the finder has a bond with to that bond, or back to 0. */
    private fun noteBonds(s: SimState, finder: Int, factor: Float) {
        if (finder < 0) return
        val bonds = mindAt(s, finder)?.bonds ?: return
        for (i in bonds.indices) {
            val slot = s.humans.slotOf(bonds[i].other)
            if (slot >= 0) closeness[slot] = bonds[i].strength * factor
        }
    }

    /** A number that is higher for those who eat sooner, with the slot in its last bits. */
    private fun turnOf(s: SimState, slot: Int, finder: Int): Long {
        val child = ageDays(s, slot) < BehaviourRates.ADULT_AGE * Limits.DAYS_PER_YEAR
        val rank = when {
            child -> CHILD_TURN
            slot == finder -> FINDER_TURN
            else -> closeness[slot]
        }
        val order = ((rank + LEAST_BOND) * 1000).toLong() * 1000 + (needOf(s, slot, Need.HUNGER) * 9).toLong()
        return (order shl SLOT_SHIFT) or (Limits.MAX_HUMANS - slot).toLong()
    }

    /**
     * Food this person would take from the store now, 0 if they have eaten, are infants or are out of its reach. Whoever is on the way
     * home has taken food along: a band that moves carries its store with it, and the way can be long.
     */
    private fun wants(s: SimState, town: Settlement, slot: Int, gain: Float): Float {
        val h = s.humans
        if (fed[slot] || h.health[slot] <= 0) return 0f
        val days = ageDays(s, slot)
        if (days < BehaviourRates.CARRIED_YEARS * Limits.DAYS_PER_YEAR) return 0f
        val full = minOf(BehaviourRates.MOST_FOOD, needOf(s, slot, Need.HUNGER) / (BehaviourRates.HUNGER_PER_FOOD * gain))
        // Off the world they live on 3 food a day
        if (h.awayUntil[slot] > s.tick) return minOf(1f, full) * BehaviourRates.AWAY_FOOD
        if (distance(s.world.side, h.tile[slot], town.home) > reachOf(s, slot) && !isGoingHome(s, slot, town)) return 0f
        return full * portion(days)
    }

    private fun isGoingHome(s: SimState, slot: Int, town: Settlement): Boolean =
        s.humans.purpose[slot].toInt() == Purpose.TRAVEL.ordinal && s.humans.target[slot] == town.home

    private fun feed(s: SimState, town: Settlement, slot: Int, food: Float, gain: Float) {
        if (food <= 0f) return
        val h = s.humans
        val each = if (h.awayUntil[slot] > s.tick) BehaviourRates.AWAY_FOOD else portion(ageDays(s, slot))
        eat(s, slot, food / each * gain)
        town.stock[FOOD] = maxOf(0f, town.stock[FOOD] - food)
        h.foodDebt[slot] += food
        fed[slot] = true
    }

    /** Takes the hunger away that this many full rations take. */
    fun eat(s: SimState, slot: Int, rations: Float) {
        val at = slot * NEEDS + Need.HUNGER.ordinal
        s.humans.needs[at] = maxOf(0f, s.humans.needs[at] - rations * BehaviourRates.HUNGER_PER_FOOD)
        count(s, slot, Instinct.EAT.ordinal)
    }

    /** How much further food goes that was prepared, over all who live there, and that is shared by count (spec 4.8). */
    private fun mealGain(day: Day, g: Int): Float {
        val aid = day.town(g).aid
        val prepared = 1 + aid[Aid.MEAL_GAIN.ordinal] * covered(aid[Aid.MEALS.ordinal], day.size(g))
        return prepared * (1 + aid[Aid.LEDGER.ordinal])
    }

    // ---- Infants

    /** Everyone under 2 is fed by their mother, or if she is gone by another woman, which half of them live through for a year. */
    fun nurse(s: SimState, day: Day, rng: Rng) {
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.health[slot] <= 0 || ageDays(s, slot) >= BehaviourRates.CARRIED_YEARS * Limits.DAYS_PER_YEAR) continue
            val mother = h.slotOf(h.mother[slot])
            val own = mother >= 0 && isHere(s, mother)
            val nurse = if (own) mother else otherWoman(s, day, slot)
            nurseOf[slot] = nurse
            if (nurse < 0) continue
            h.needs[slot * NEEDS + Need.THIRST.ordinal] = 0f
            val at = nurse * NEEDS + Need.HUNGER.ordinal
            if (h.needs[at] + NURSING_HUNGER > FULL) continue
            h.needs[at] += NURSING_HUNGER
            h.needs[slot * NEEDS + Need.HUNGER.ordinal] = 0f
            count(s, nurse, Instinct.CARE_FOR_YOUNG.ordinal)
            if (!own && rng.chance(BehaviourRates.ORPHAN_DEATH)) h.hurt(slot, DeathCause.HUNGER, BehaviourRates.SUDDEN_DEATH)
        }
    }

    /** The next grown woman of the settlement who has enough to give. They take turns, so nobody has to look at them all. */
    private fun otherWoman(s: SimState, day: Day, infant: Int): Int {
        val g = day.groupOf[infant]
        if (g < 0) return -1
        val size = day.size(g)
        for (i in 1..size) {
            val turn = (nurseTurn[g] + i) % size
            val slot = day.members[day.memberStart[g] + turn]
            if (s.humans.sex[slot].toInt() != Sex.F.ordinal || !isAdult(s, slot) || !isHere(s, slot)) continue
            if (needOf(s, slot, Need.HUNGER) + NURSING_HUNGER > FULL) continue
            nurseTurn[g] = turn
            return slot
        }
        return -1
    }

    private companion object {
        val FOOD = Good.FOOD.ordinal
        const val FULL = 100f
        const val NURSING_HUNGER = BehaviourRates.NURSING_FOOD * BehaviourRates.HUNGER_PER_FOOD

        /** Turns of a shared meal: bonds are from -100 to 100, and these come before them. */
        const val LEAST_BOND = 100f
        const val FINDER_TURN = 101f
        const val CHILD_TURN = 102f
        const val SLOT_SHIFT = 14
        const val SLOT_BITS = (1L shl SLOT_SHIFT) - 1
    }
}

/** Whether they are alive and in this world today. */
internal fun isHere(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0 && s.humans.awayUntil[slot] <= s.tick

/** The share of [members] that help for [people] covers. */
internal fun covered(people: Float, members: Int): Float = if (members == 0) 0f else minOf(1f, people / members)

/** Adds a day of what stands at [index] in `did`. */
internal fun count(s: SimState, slot: Int, index: Int) {
    val at = slot * (Instinct.entries.size + s.tree.actions.size) + index
    val before = s.humans.did[at]
    if (before < Short.MAX_VALUE) s.humans.did[at] = (before + 1).toShort()
}
