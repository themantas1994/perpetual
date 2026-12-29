package game.perpetual.core.humans

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.poisonAt
import game.perpetual.core.world.warmthOfRow

/**
 * One day of every body (spec 4.3, 4.11, 4.12, 4.17): needs rise, the air, the land and the weather harm, accidents happen and
 * health comes back; then the dead are ended, children are born and more are conceived. It alone ends lives during a tick.
 */
class LifecycleSystem internal constructor(private val calls: LifeCalls) : SimSystem {
    constructor() : this(RealCalls)

    override val name: String = "lifecycle"

    // Scratch space and figures of the tree, all of which can be worked out again. Nothing else is kept between ticks
    private var warmth = FloatArray(0)
    private var inBlock = IntArray(0)
    private var tree: TechTree? = null
    private var heavy = BooleanArray(0)
    private var risk = FloatArray(0)
    private var blast = BooleanArray(0)
    private val ids = IntArray(Limits.MAX_HUMANS)
    private val causes = arrayOfNulls<DeathCause>(Limits.MAX_HUMANS)
    private val withBaby = BooleanArray(Limits.MAX_HUMANS)
    private var dead = 0

    override fun update(state: SimState, ctx: SimContext) {
        prepare(state)
        val healers = BestOfSettlement(Mode.TREAT, calls)
        live(state, ctx, healers)
        for (i in 0 until dead) kill(state, ids[i], checkNotNull(causes[i]), ctx, calls)
        births(state, ctx, healers)
        conceptions(state, ctx, calls, withBaby)
    }

    private fun prepare(s: SimState) {
        if (tree !== s.tree) readTree(s.tree)
        val side = s.world.side
        if (warmth.size != side) warmth = FloatArray(side)
        for (y in 0 until side) warmth[y] = warmthOfRow(s, y)
        val across = (side + Limits.BLOCK - 1) / Limits.BLOCK
        if (inBlock.size != across * across) inBlock = IntArray(across * across)
        inBlock.fill(0)
        val h = s.humans
        for (slot in 0 until h.count) inBlock[block(h.tile[slot], side)]++
        dead = 0
    }

    private fun readTree(of: TechTree) {
        tree = of
        heavy = BooleanArray(of.actions.size) { of.actions[it].mode in HEAVY }
        blast = BooleanArray(of.actions.size) { of.actions[it].id in BLASTING }
        risk = FloatArray(of.actions.size) {
            val action = of.actions[it]
            when {
                action.id in MINING -> LifecycleRates.MINING
                action.id in HUNTING -> LifecycleRates.HUNTING
                action.mode == Mode.BUILD_HOME || action.mode == Mode.BUILD_WAY -> LifecycleRates.BUILDING
                else -> 1f
            }
        }
    }

    private fun block(tile: Int, side: Int): Int =
        tile / side / Limits.BLOCK * ((side + Limits.BLOCK - 1) / Limits.BLOCK) + tile % side / Limits.BLOCK

    /** The day of each living person. Those who die are only noted, so that no slot moves. */
    private fun live(s: SimState, ctx: SimContext, healers: BestOfSettlement) {
        val h = s.humans
        val rng = ctx.rng(Stream.LIFECYCLE)
        val chill = Chill(s, ctx)
        for (i in 0 until h.count * DeathCause.entries.size) h.harm[i] *= LifecycleRates.HARM_KEPT
        for (slot in 0 until h.count) {
            val away = h.awayUntil[slot] > s.tick
            val home = atHome(s, slot)
            needs(s, slot, home, away)
            if (!away) surroundings(s, slot, home, chill)
            accident(s, slot, ctx, rng)
            h.clothing[slot] = maxOf(0f, h.clothing[slot] - LifecycleRates.CLOTHING_WEAR)
            recover(s, slot)
            when {
                h.health[slot] <= 0f -> note(h.id[slot], worstHarm(s, slot))
                h.soul[slot] < 0 && diesOfAge(s, slot, ctx, rng, healers) -> note(h.id[slot], DeathCause.AGE)
            }
        }
    }

    private fun note(id: Int, cause: DeathCause) {
        ids[dead] = id
        causes[dead] = cause
        dead++
    }

    /** The site type of their home if they are by it, else 0. */
    private fun atHome(s: SimState, slot: Int): Int {
        val type = homeType(s, slot)
        return if (type != 0 && near(s.humans.tile[slot], s.humans.home[slot], s.world.side, LifecycleRates.AT_HOME)) type else 0
    }

    /** The site type of their home if it is still a home, else 0. */
    private fun homeType(s: SimState, slot: Int): Int {
        val home = s.humans.home[slot]
        if (home < 0) return 0
        val type = s.world.siteType[home].toInt()
        return if (type in SiteType.HUT.ordinal..SiteType.TOWER.ordinal) type else 0
    }

    private fun needs(s: SimState, slot: Int, home: Int, away: Boolean) {
        val h = s.humans
        val needs = h.needs
        val tile = h.tile[slot]
        val first = slot * NEEDS
        val town = if (h.settlement[slot] < 0) null else s.settlement(h.settlement[slot])
        val atTown = town != null && near(tile, town.home, s.world.side, LifecycleRates.AT_HOME)
        val endurance = h.traits[slot * TRAITS + Trait.ENDURANCE.ordinal]
        val frailty = LifecycleRates.ENDURANCE_BASE - LifecycleRates.ENDURANCE_GAIN * endurance

        val hunger = first + Need.HUNGER.ordinal
        needs[hunger] = minOf(FULL, needs[hunger] + LifecycleRates.HUNGER_RISE)

        val thirst = first + Need.THIRST.ordinal
        if (!away) needs[thirst] = minOf(FULL, needs[thirst] + LifecycleRates.THIRST_RISE)

        // Sleep comes by itself at home, to those who rested, and to those who have no home to go to
        val doing = h.doing[slot].toInt()
        val homeless = town == null && homeType(s, slot) == 0
        val sleeps = home != 0 || atTown || homeless || doing < 0 || doing == Instinct.SLEEP.ordinal
        val work = doing - Instinct.entries.size
        val rise = LifecycleRates.FATIGUE_RISE + if (work >= 0 && heavy[work]) LifecycleRates.HEAVY_WORK_FATIGUE else 0f
        val fatigue = first + Need.FATIGUE.ordinal
        needs[fatigue] = (needs[fatigue] + rise - if (sleeps) LifecycleRates.SLEEP else 0f).coerceIn(0f, FULL)

        var felt = warmth[tile / s.world.side] + h.clothing[slot]
        if (home != 0) felt += LifecycleRates.HOME_WARMTH[home - SiteType.HUT.ordinal]
        if (town != null && atTown && town.hearthLit) felt += LifecycleRates.HEARTH_WARMTH
        val missing = if (away) 0f else h.tolerance[slot * TOLERANCES + Tol.WARMTH_MIN.ordinal] - felt
        val cold = first + Need.COLD.ordinal
        needs[cold] = if (missing > 0f) {
            minOf(FULL, needs[cold] + missing * LifecycleRates.COLD_PER_DEGREE)
        } else {
            maxOf(0f, needs[cold] - LifecycleRates.COLD_FALL)
        }

        val social = first + Need.SOCIAL.ordinal
        val company = inBlock[block(tile, s.world.side)] > 1
        val lonely = LifecycleRates.SOCIAL_RISE * (0.5f + h.traits[slot * TRAITS + Trait.SOCIABILITY.ordinal])
        needs[social] = (needs[social] + lonely - if (company) LifecycleRates.COMPANY else 0f).coerceIn(0f, FULL)

        if (needs[hunger] >= FULL) h.hurt(slot, DeathCause.HUNGER, LifecycleRates.HUNGER_HARM * frailty)
        if (!away && needs[thirst] >= FULL) h.hurt(slot, DeathCause.THIRST, LifecycleRates.THIRST_HARM)
        if (!away && needs[cold] >= FULL) h.hurt(slot, DeathCause.COLD, LifecycleRates.COLD_HARM)
        // No cause of death is named after tiredness or loneliness: both count as accidents
        if (needs[fatigue] >= FULL) h.hurt(slot, DeathCause.ACCIDENT, LifecycleRates.FATIGUE_HARM * frailty)
        if (needs[social] >= FULL) h.hurt(slot, DeathCause.ACCIDENT, LifecycleRates.SOCIAL_HARM)
    }

    /** Suffocation, heat and the poison of land and air (spec 4.12). */
    private fun surroundings(s: SimState, slot: Int, home: Int, chill: Chill) {
        val h = s.humans
        val tile = h.tile[slot]
        val air = s.world.air
        if (air.oxygen < Limits.BREATHE_OXYGEN) {
            val short = Limits.BREATHE_OXYGEN - air.oxygen
            h.hurt(slot, DeathCause.SUFFOCATION, LifecycleRates.SUFFOCATION_BASE + LifecycleRates.SUFFOCATION_PER_POINT * short)
        }
        var excess = warmth[tile / s.world.side] - h.tolerance[slot * TOLERANCES + Tol.WARMTH_MAX.ordinal]
        if (home != 0) {
            excess -= LifecycleRates.HOME_COOLING
            if (excess > 0f && chill.at(h.settlement[slot])) {
                excess -= LifecycleRates.CHILL_COOLING - LifecycleRates.HOME_COOLING
            }
        }
        if (excess > 0f) h.hurt(slot, DeathCause.HEAT, LifecycleRates.HEAT_PER_POINT * excess)

        val stands = h.tolerance[slot * TOLERANCES + Tol.POISON_MAX.ordinal]
        val poison = LifecycleRates.LAND_POISON * maxOf(0f, poisonAt(s, tile) - stands) +
            LifecycleRates.AIR_POISON * maxOf(0f, air.poison - stands)
        if (poison > 0f) h.hurt(slot, DeathCause.POISON, poison)
    }

    /** Which settlements have a member who can do `chill` now. Each is asked about at most once a day. */
    private inner class Chill(private val s: SimState, private val ctx: SimContext) {
        private val asked = mutableMapOf<Int, Boolean>()

        fun at(town: Int): Boolean {
            if (town < 0) return false
            return asked.getOrPut(town) {
                val action = s.tree.actions.firstOrNull { it.id == "chill" } ?: return@getOrPut false
                val h = s.humans
                (0 until h.count).any {
                    h.settlement[it] == town && s.knows(it, action.givenBy) && calls.canDo(s, it, action, ctx)
                }
            }
        }
    }

    /** The accidents of everyday life: most wound, the rest kill. */
    private fun accident(s: SimState, slot: Int, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val work = h.doing[slot] - Instinct.entries.size
        var chance = LifecycleRates.ACCIDENT
        if (work >= 0) chance *= risk[work]
        val town = if (h.settlement[slot] < 0) null else s.settlement(h.settlement[slot])
        if (town != null && town.order > LifecycleRates.ORDERLY) chance *= LifecycleRates.ORDERLY_FACTOR
        if (rng.float() >= chance) return

        val tile = h.tile[slot]
        if (work >= 0 && blast[work]) ctx.signs.raise(tile, Phenomenon.FLASH_BURN.ordinal)
        if (rng.float() >= LifecycleRates.WOUND_SHARE) {
            h.hurt(slot, DeathCause.ACCIDENT, SUDDEN_DEATH)
            return
        }
        val wound = LifecycleRates.WOUND_LEAST + LifecycleRates.WOUND_RANGE * rng.float()
        h.hurt(slot, DeathCause.ACCIDENT, wound)
        h.wound[slot] = minOf(FULL, h.wound[slot] + wound)
        ctx.events += SimEvent(
            s.tick,
            EventKind.INJURY,
            actor = h.id[slot],
            tile = tile,
            tag = DeathCause.ACCIDENT.name,
            actorName = h.name[slot],
        )
    }

    /** Health comes back to those who are not ill and in no great need. */
    private fun recover(s: SimState, slot: Int) {
        val h = s.humans
        if (h.health[slot] <= 0f || h.infection[slot] >= 0) return
        for (i in slot * NEEDS until slot * NEEDS + NEEDS) if (h.needs[i] > LifecycleRates.REGAIN_NEED_LIMIT) return
        val endurance = h.traits[slot * TRAITS + Trait.ENDURANCE.ordinal]
        h.health[slot] = minOf(FULL, h.health[slot] + LifecycleRates.REGAIN + LifecycleRates.REGAIN_PER_ENDURANCE * endurance)
    }

    /** The cause that took the most health lately, or the player if none took any. */
    private fun worstHarm(s: SimState, slot: Int): DeathCause {
        var worst = DeathCause.GOD
        var most = 0f
        for (cause in DeathCause.entries) {
            val lost = s.humans.harm[slot * DeathCause.entries.size + cause.ordinal]
            if (lost > most) {
                most = lost
                worst = cause
            }
        }
        return worst
    }

    /** Old age, for those without a soul: certain at their maximum age, and before that a chance that grows with the years. */
    private fun diesOfAge(s: SimState, slot: Int, ctx: SimContext, rng: Rng, healers: BestOfSettlement): Boolean {
        val h = s.humans
        val years = (s.tick - h.bornTick[slot]).toFloat() / Limits.DAYS_PER_YEAR
        if (years >= h.maxAgeYears[slot]) return true
        val hazard = LifecycleRates.AGE_HAZARD * StrictMath.exp(LifecycleRates.AGE_GROWTH * years) / Limits.DAYS_PER_YEAR
        val draw = rng.float()
        // Care only lowers the chance, so the healers are asked only when the draw could be a death
        if (draw >= hazard) return false
        val treat = healers.of(s, h.settlement[slot], ctx)
        var care = maxOf(LifecycleRates.LEAST_CARE, 1f / (1f + LifecycleRates.CARE_PER_TREAT * treat))
        if (h.slowAgeingUntil[slot] > s.tick) care *= LifecycleRates.SLOW_AGEING
        return draw < hazard * care
    }

    /** The women who are due. Their ids are taken first, because a death in childbirth moves slots. */
    private fun births(s: SimState, ctx: SimContext, healers: BestOfSettlement) {
        val h = s.humans
        var due = 0
        for (slot in 0 until h.count) if (h.dueTick[slot] in 0..s.tick) ids[due++] = h.id[slot]
        if (due == 0) return
        val midwives = BestOfSettlement(Mode.MIDWIFE, calls)
        for (i in 0 until due) deliver(s, ids[i], ctx, calls, midwives, healers)
    }

    private companion object {
        const val SUDDEN_DEATH = 1000f

        /** Work that tires more. */
        val HEAVY = listOf(
            Mode.HARVEST_ANIMAL, Mode.FARM, Mode.CARRY, Mode.SUPPLY_WATER, Mode.BUILD_HOME, Mode.BUILD_WAY, Mode.RESHAPE,
            Mode.EXTRACT, Mode.SMELT,
        )
        val MINING = listOf("mine", "mineCoal")
        val HUNTING = listOf("hunt", "shoot", "trap", "fish")
        val BLASTING = listOf("makePowder", "refine")
    }
}
