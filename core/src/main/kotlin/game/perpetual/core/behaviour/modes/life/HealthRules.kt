package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/**
 * TREAT: one patient a day, the worst off of the settlement who has not been seen to. `DiseaseSystem` makes the illness of the
 * treated less deadly. The first `ward` puts up a hospital, where the work goes further.
 */
internal class TreatRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        hasMedicine(s, slot, town, ctx) && patient(s, town) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex = s.humans.tile[patient(s, town)]

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val sick = patient(s, town)
        if (sick < 0 || !hasMedicine(s, slot, town, ctx)) return
        val h = s.humans
        val hospital = hasSite(s, town.home, SiteType.HOSPITAL)
        val effect = if (hospital) e * LifeModeRates.SITE_BONUS else e
        h.health[sick] = minOf(100f, h.health[sick] + LifeModeRates.HEAL_PER_E * effect)
        h.wound[sick] = maxOf(0f, h.wound[sick] - LifeModeRates.WOUND_PER_E * effect)
        if (h.infection[sick] >= 0) h.treated[sick] = maxOf(h.treated[sick], effect)
        val medicine = Good.MEDICINE.ordinal
        if (town.stock[medicine] >= LifeModeRates.MEDICINE_USED) town.stock[medicine] -= LifeModeRates.MEDICINE_USED
        if (sick != slot) parts.changeBond(s, h.id[slot], h.id[sick], LifeModeRates.HEALING_BOND)
        tally.setDone(s, h.id[sick], PATIENT)
        if (a.id == "operate" && !knowsAction(s, slot, "sterilise") &&
            ctx.rng(Stream.BEHAVIOUR).chance(LifeModeRates.OPERATION_RISK)
        ) {
            h.hurt(sick, DeathCause.DISEASE, LifeModeRates.OPERATION_HARM)
        }
        if (!hospital && a.id == "ward") {
            val t = nearestTile(s.world.side, town.home, LifeModeRates.TOWN_RANGE) { isFree(s, it) }
            if (t >= 0) makeSite(s, t, SiteType.HOSPITAL, levelOf(e))
        }
    }

    /** From the store, or made on the spot from edible plants within reach. */
    private fun hasMedicine(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean =
        town.stock[Good.MEDICINE.ordinal] >= LifeModeRates.MEDICINE_USED ||
            ctx.resources.mask(town.home, parts.reachOf(s, slot)) and (1 shl ResourceTag.EDIBLE.ordinal) != 0

    private fun patient(s: SimState, town: Settlement): Int {
        val h = s.humans
        var best = -1
        var worst = 0f
        tally.forMembers(s, town.id) { slot ->
            val ill = h.infection[slot] >= 0
            val needs = h.health[slot] < 100f || h.wound[slot] > 0f || (ill && h.treated[slot] <= 0f)
            if (needs && isHere(s, slot) && !tally.isDone(s, h.id[slot], PATIENT)) {
                val state = h.health[slot] - h.wound[slot] - if (ill) LifeModeRates.SICK_URGENCY else 0f
                if (best < 0 || state < worst || (state == worst && h.id[slot] < h.id[best])) {
                    best = slot
                    worst = state
                }
            }
        }
        return best
    }

    private companion object {
        /** Marks a person as treated today. Actions are marked by their index, which is never below 0. */
        const val PATIENT = -1
    }
}

/**
 * PREVENT: less catching for a month. `vaccinate` also makes people immune to one strain. One person a day works at each, and
 * only while it would add to what is in force.
 */
internal class PreventRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (tally.isDone(s, town.id, a.index)) return false
        if (a.id != VACCINATE) return parts.effect(s, slot, a) >= town.aid[Aid.PREVENTION.ordinal]
        val strain = strainFor(s, town)
        if (strain < 0) return false
        tally.forMembers(s, town.id) { if (canBeImmunised(s, it, strain)) return true }
        return false
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        tally.setDone(s, town.id, a.index)
        town.raise(Aid.PREVENTION, e)
        if (a.id != VACCINATE) return
        val strain = strainFor(s, town)
        if (strain < 0) return
        var left = (LifeModeRates.VACCINATED_PER_E * e).toInt()
        val immunity = checkNotNull(s.strains[strain]).immunityDays
        tally.forMembers(s, town.id) {
            if (left > 0 && canBeImmunised(s, it, strain)) {
                s.humans.immuneUntil[it * s.strains.size + strain] = s.tick + immunity
                left--
            }
        }
    }

    private fun canBeImmunised(s: SimState, slot: Int, strain: Int): Boolean =
        isHere(s, slot) && s.humans.infection[slot] < 0 && s.humans.immuneUntil[slot * s.strains.size + strain] <= s.tick

    /** The strain that most members have, else the first there is, -1 for none. */
    private fun strainFor(s: SimState, town: Settlement): Int {
        val sick = IntArray(s.strains.size)
        tally.forMembers(s, town.id) {
            val strain = s.humans.infection[it].toInt()
            if (strain >= 0) sick[strain]++
        }
        var best = -1
        for (i in s.strains.indices) if (s.strains[i] != null && (best < 0 || sick[i] > sick[best])) best = i
        return best
    }

    private companion object {
        const val VACCINATE = "vaccinate"
    }
}

/** MIDWIFE: one for each birth that is near. `LifecycleSystem` makes the birth safer; the work itself only practises. */
internal class MidwifeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        due(s, town).size > (tally.midwives[town.id] ?: 0)

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val due = due(s, town)
        return s.humans.tile[due[tally.midwives[town.id] ?: 0]]
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        tally.today(s)
        tally.midwives[town.id] = (tally.midwives[town.id] ?: 0) + 1
    }

    /** The women of the settlement whose time is near, the soonest first. */
    private fun due(s: SimState, town: Settlement): List<Int> {
        val h = s.humans
        val due = ArrayList<Int>()
        tally.forMembers(s, town.id) {
            if (h.dueTick[it] >= 0 && h.dueTick[it] - s.tick <= LifeModeRates.MIDWIFE_DAYS && isHere(s, it)) due += it
        }
        due.sortWith(compareBy({ h.dueTick[it] }, { h.id[it] }))
        return due
    }
}

/** CLEAN_AIR: the taint of 9 tiles goes, and the air moves back towards its base. Anyone can do it, anywhere. */
internal class CleanAirRule(parts: LifeParts, tally: Tally) : ReachingRule(parts, tally) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = target(s, slot, a, ctx) >= 0

    override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val centre = townOf(s, slot)?.home ?: s.humans.tile[slot]
        var worst = -1
        forTiles(s.world.side, centre, range(s, slot)) {
            if (isLand(s, it) && s.world.taint[it] > (if (worst < 0) 0 else s.world.taint[worst].toInt())) worst = it
        }
        if (worst >= 0) return worst
        val air = s.world.air
        val base = s.world.airBase
        return if (air.poison != base.poison || air.carbonDioxide != base.carbonDioxide) centre else -1
    }

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val whole = e.toInt()
        forTiles(s.world.side, s.humans.tile[slot], 1) { t ->
            if (s.world.taint[t] > 0) {
                val gone = whole + if (e > whole && rng.chance(e - whole)) 1 else 0
                s.world.taint[t] = maxOf(0, s.world.taint[t] - gone).toByte()
            }
        }
        val air = s.world.air
        val base = s.world.airBase
        val step = LifeModeRates.AIR_PER_E * e
        s.world.air = air.copy(
            poison = towards(air.poison, base.poison, step),
            carbonDioxide = towards(air.carbonDioxide, base.carbonDioxide, step),
        )
    }

    private fun towards(from: Float, to: Float, step: Float): Float = if (from < to) minOf(to, from + step) else maxOf(to, from - step)
}

/** SLOW_AGEING: for a year old age takes half as many, the oldest first. Nobody gets older than their maximum. */
internal class SlowAgeingRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        tally.forMembers(s, town.id) { if (isOpen(s, it)) return true }
        return false
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val open = ArrayList<Int>()
        tally.forMembers(s, town.id) { if (isOpen(s, it)) open += it }
        open.sortWith(compareBy({ h.bornTick[it] }, { h.id[it] }))
        for (i in 0 until minOf(open.size, (LifeModeRates.SLOWED_PER_E * e).toInt())) {
            h.slowAgeingUntil[open[i]] = s.tick + LifeModeRates.SLOWED_DAYS
        }
    }

    /** Grown, mortal and not covered. A Perpetual does not die of age. */
    private fun isOpen(s: SimState, slot: Int): Boolean = isHere(s, slot) && s.humans.soul[slot] < 0 &&
        s.humans.slowAgeingUntil[slot] <= s.tick && yearsOf(s, slot) >= LifeModeRates.SLOWED_FROM_YEARS
}
