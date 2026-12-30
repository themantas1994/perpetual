package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/**
 * TREAT: one patient a day, the worst off of the settlement who has not been seen to. `DiseaseSystem` makes the illness of the
 * treated less deadly. The first `ward` puts up a hospital, where the work goes further. The order of the patients is taken at the
 * first question of the day: whoever is hurt after it waits for tomorrow.
 */
internal class TreatRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    private val patients = TownList(tally)

    /** By slot, the day and the id of whoever was treated. */
    private var treatedOn = IntArray(0)
    private var treated = IntArray(0)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (!hasMedicine(s, slot, town, ctx)) return -1
        val sick = patient(s, g)
        return if (sick < 0) -1 else s.humans.tile[sick]
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val sick = patient(s, g)
        if (sick < 0 || !hasMedicine(s, slot, town, ctx)) return
        val h = s.humans
        val hospital = tally.places.has(s, g, SiteType.HOSPITAL)
        val effect = if (hospital) e * LifeModeRates.SITE_BONUS else e
        h.health[sick] = minOf(100f, h.health[sick] + LifeModeRates.HEAL_PER_E * effect)
        h.wound[sick] = maxOf(0f, h.wound[sick] - LifeModeRates.WOUND_PER_E * effect)
        if (h.infection[sick] >= 0) h.treated[sick] = maxOf(h.treated[sick], effect)
        val medicine = Good.MEDICINE.ordinal
        if (town.stock[medicine] >= LifeModeRates.MEDICINE_USED) town.stock[medicine] -= LifeModeRates.MEDICINE_USED
        if (sick != slot) parts.changeBond(s, h.id[slot], h.id[sick], LifeModeRates.HEALING_BOND)
        setTreated(s, sick)
        if (variant(a) == Variant.OPERATE && !knows(s, slot, tally.tree.sterilise) &&
            ctx.rng(Stream.BEHAVIOUR).chance(LifeModeRates.OPERATION_RISK)
        ) {
            h.hurt(sick, DeathCause.DISEASE, LifeModeRates.OPERATION_HARM)
            if (h.health[sick] <= 0f) tally.gone(g)
        }
        if (!hospital && variant(a) == Variant.WARD) {
            val t = tally.places.free(s, g)
            if (t >= 0) {
                makeSite(s, t, SiteType.HOSPITAL, levelOf(e))
                tally.places.made(s, SiteType.HOSPITAL)
            }
        }
    }

    /** From the store, or made on the spot from edible plants within reach. */
    private fun hasMedicine(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean {
        if (town.stock[Good.MEDICINE.ordinal] >= LifeModeRates.MEDICINE_USED) return true
        val reach = parts.reachOf(s, slot)
        val away = ctx.resources.distance(ResourceTag.EDIBLE, town.home)
        // A distance of 255 also says that there is none anywhere
        return if (away < NOWHERE) away <= reach else ctx.resources.mask(town.home, reach) and (1 shl ResourceTag.EDIBLE.ordinal) != 0
    }

    /** The slot of the next patient, -1 for none. */
    private fun patient(s: SimState, g: Int): Int {
        val h = s.humans
        patients.build(s, g) { slot ->
            val ill = h.infection[slot] >= 0
            val needs = h.health[slot] < 100f || h.wound[slot] > 0f || (ill && h.treated[slot] <= 0f)
            if (needs && isHere(s, slot) && !isTreated(s, slot)) {
                keyOf(sortable(h.health[slot] - h.wound[slot] - if (ill) LifeModeRates.SICK_URGENCY else 0f), h.id[slot])
            } else {
                TownList.LEAVE_OUT
            }
        }
        var front = patients.front(g)
        while (front < patients.size(g)) {
            val slot = patients.slot(s, g, front)
            if (slot >= 0 && isHere(s, slot) && !isTreated(s, slot)) {
                patients.passOver(g, front)
                return slot
            }
            front++
        }
        patients.passOver(g, front)
        return -1
    }

    private fun isTreated(s: SimState, slot: Int): Boolean =
        slot < treated.size && treatedOn[slot] == tally.day && treated[slot] == s.humans.id[slot]

    private fun setTreated(s: SimState, slot: Int) {
        if (slot >= treated.size) {
            val room = maxOf(s.humans.count, minOf(Limits.MAX_HUMANS, s.humans.count * 2))
            treated = treated.copyOf(room)
            treatedOn = treatedOn.copyOf(room)
        }
        treated[slot] = s.humans.id[slot]
        treatedOn[slot] = tally.day
    }

    private companion object {
        const val NOWHERE = 255
    }
}

/**
 * PREVENT: less catching for a month. `vaccinate` also makes people immune to one strain. One person a day works at each.
 */
internal class PreventRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, the strain to vaccinate against and how many of those here it can still be given to. */
    private val vaccine = tally.whoIsHere(Kept(tally, 2))

    /** By strain, how many of a settlement have it. */
    private var sick = IntArray(0)

    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        if (tally.isDone(s, g, a.index)) return false
        if (variant(a) != Variant.VACCINATE) return true
        survey(s, g)
        return vaccine.get(g, COUNT) > 0
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        tally.setDone(s, g, a.index)
        town.raise(Aid.PREVENTION, e)
        if (variant(a) != Variant.VACCINATE) return
        survey(s, g)
        val strain = vaccine.get(g, STRAIN)
        if (strain < 0) return
        var left = (LifeModeRates.VACCINATED_PER_E * e).toInt()
        val immunity = checkNotNull(s.strains[strain]).immunityDays
        tally.forMembers(s, g) {
            if (left > 0 && canBeImmunised(s, it, strain)) {
                s.humans.immuneUntil[it * s.strains.size + strain] = s.tick + immunity
                left--
            }
        }
        vaccine.forget(g)
    }

    private fun survey(s: SimState, g: Int) {
        if (vaccine.get(g, STRAIN) != UNKNOWN) return
        val strain = strainFor(s, g)
        var count = 0
        if (strain >= 0) tally.forMembers(s, g) { if (canBeImmunised(s, it, strain)) count++ }
        vaccine.put(g, STRAIN, strain)
        vaccine.put(g, COUNT, count)
    }

    private fun canBeImmunised(s: SimState, slot: Int, strain: Int): Boolean =
        isHere(s, slot) && s.humans.infection[slot] < 0 && s.humans.immuneUntil[slot * s.strains.size + strain] <= s.tick

    /** The strain that most members have, else the first there is, -1 for none. */
    private fun strainFor(s: SimState, g: Int): Int {
        if (sick.size < s.strains.size) sick = IntArray(s.strains.size)
        sick.fill(0)
        tally.forMembers(s, g) {
            val strain = s.humans.infection[it].toInt()
            if (strain >= 0) sick[strain]++
        }
        var best = -1
        for (i in s.strains.indices) if (s.strains[i] != null && (best < 0 || sick[i] > sick[best])) best = i
        return best
    }

    private companion object {
        const val STRAIN = 0
        const val COUNT = 1
    }
}

/** MIDWIFE: one for each birth that is near. `LifecycleSystem` makes the birth safer; the work itself only practises. */
internal class MidwifeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, the women whose time is near, the soonest first. */
    private val due = tally.whoIsHere(TownList(tally))

    /** How many of them have their midwife today. */
    private val midwives = DayCount(tally)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val h = s.humans
        due.build(s, g) {
            if (h.dueTick[it] >= 0 && h.dueTick[it] - s.tick <= LifeModeRates.MIDWIFE_DAYS && isHere(s, it)) {
                keyOf(h.dueTick[it], h.id[it])
            } else {
                TownList.LEAVE_OUT
            }
        }
        val next = midwives.get(s, g)
        if (next >= due.size(g)) return -1
        val mother = due.slot(s, g, next)
        return if (mother < 0) -1 else h.tile[mother]
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        midwives.set(s, g, midwives.get(s, g) + 1)
    }
}

/** CLEAN_AIR: the taint of 9 tiles goes, and the air moves back towards its base. Anyone can do it, anywhere. */
internal class CleanAirRule(parts: LifeParts, tally: Tally) : ReachingRule(parts, tally) {
    /** By settlement and range, the most tainted land near home. */
    private val worst = Kept(tally, Tally.RANGE_SLOTS)

    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = target(s, slot, a, ctx) >= 0

    override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
        tally.begin(s)
        val g = tally.townOf(s, slot)
        val centre = if (g < 0) s.humans.tile[slot] else s.settlements[g].home
        val range = range(s, slot)
        val tainted = if (g < 0) look(s, centre, range) else worst.find(g, tally.rangeSlot(range), { true }) { look(s, centre, range) }
        if (tainted >= 0) return tainted
        val air = s.world.air
        val base = s.world.airBase
        return if (air.poison != base.poison || air.carbonDioxide != base.carbonDioxide) centre else -1
    }

    private fun look(s: SimState, centre: TileIndex, range: Int): TileIndex {
        var found = -1
        forTiles(s.world.side, centre, range) {
            if (isLand(s, it) && s.world.taint[it] > (if (found < 0) 0 else s.world.taint[found].toInt())) found = it
        }
        return found
    }

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        tally.begin(s)
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val whole = e.toInt()
        val here = s.humans.tile[slot]
        var cleaned = false
        var soil = false
        forTiles(s.world.side, here, 1) { t ->
            if (s.world.taint[t] > 0) {
                val before = isSoil(s, t)
                val gone = whole + if (e > whole && rng.chance(e - whole)) 1 else 0
                s.world.taint[t] = maxOf(0, s.world.taint[t] - gone).toByte()
                cleaned = true
                if (before != isSoil(s, t)) soil = true
            }
        }
        if (soil) tally.places.freed()
        if (cleaned) forget(s, here)
        val air = s.world.air
        val base = s.world.airBase
        val step = LifeModeRates.AIR_PER_E * e
        if (air.poison != base.poison || air.carbonDioxide != base.carbonDioxide) {
            s.world.air = air.copy(
                poison = towards(air.poison, base.poison, step),
                carbonDioxide = towards(air.carbonDioxide, base.carbonDioxide, step),
            )
        }
    }

    /** The land around [t] is cleaner: the towns that can see it look again. */
    private fun forget(s: SimState, t: TileIndex) {
        for (g in 0 until s.settlements.size) {
            if (tilesBetween(s.world.side, s.settlements[g].home, t) <= LifeModeRates.FETCH_RANGE + 1) worst.forget(g)
        }
    }

    private fun towards(from: Float, to: Float, step: Float): Float = if (from < to) minOf(to, from + step) else maxOf(to, from - step)
}

/** SLOW_AGEING: for a year old age takes half as many, the oldest first. Nobody gets older than their maximum. */
internal class SlowAgeingRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, those who could be covered, the oldest first. */
    private val open = TownList(tally)

    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean = next(s, g) >= 0

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        var left = (LifeModeRates.SLOWED_PER_E * e).toInt()
        while (left > 0) {
            val member = next(s, g)
            if (member < 0) return
            s.humans.slowAgeingUntil[member] = s.tick + LifeModeRates.SLOWED_DAYS
            left--
        }
    }

    /** The slot of the oldest who can be covered, -1 for none. */
    private fun next(s: SimState, g: Int): Int {
        val h = s.humans
        open.build(s, g) { if (isOpen(s, it)) keyOf(h.bornTick[it], h.id[it]) else TownList.LEAVE_OUT }
        var front = open.front(g)
        while (front < open.size(g)) {
            val member = open.slot(s, g, front)
            if (member >= 0 && isOpen(s, member)) {
                open.passOver(g, front)
                return member
            }
            front++
        }
        open.passOver(g, front)
        return -1
    }

    /** Grown, mortal and not covered. A Perpetual does not die of age. */
    private fun isOpen(s: SimState, slot: Int): Boolean = isHere(s, slot) && s.humans.soul[slot] < 0 &&
        s.humans.slowAgeingUntil[slot] <= s.tick && yearsOf(s, slot) >= LifeModeRates.SLOWED_FROM_YEARS
}
