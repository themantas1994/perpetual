package game.perpetual.core.nature

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait

/**
 * The best effect of a mode that the person in a slot can have now, as `behaviour.bestEffect`. It is an interface of its own
 * because a function type would box the slot and the result of every call (spec 9.8).
 */
fun interface BestEffect {
    fun of(state: SimState, slot: Int, mode: Mode, ctx: SimContext): Float
}

/** Animals that attack people (spec 3.4). [bestEffect] is asked only for people who know an ARM action. */
internal class Attacks(private val bestEffect: BestEffect) {
    /** The nodes that give an ARM action, as a set like `Humans.known`, and the tree they were read from. */
    private val arms = LongArray(KNOWN_LONGS)
    private var armsOf: TechTree? = null

    /** Whether a person knows an action of mode ARM, with or without what it needs. */
    fun knowsArms(state: SimState, slot: Int): Boolean {
        if (armsOf !== state.tree) {
            arms.fill(0L)
            for (action in state.tree.actions) {
                val word = action.givenBy / Long.SIZE_BITS
                if (action.mode == Mode.ARM) arms[word] = arms[word] or (1L shl (action.givenBy % Long.SIZE_BITS))
            }
            armsOf = state.tree
        }
        for (i in 0 until KNOWN_LONGS) if (state.humans.known[slot * KNOWN_LONGS + i] and arms[i] != 0L) return true
        return false
    }

    /** The animal in [slot] attacks the nearest person it can choose. False if there is nobody. */
    fun attack(state: SimState, ctx: SimContext, rng: Rng, slot: Int): Boolean {
        val animals = state.animals
        val humans = state.humans
        val kind = state.animalSpecies[animals.species[slot].toInt() and 0xFF]
        val victim = victimOf(state, animals.tile[slot], kind.speed)
        if (victim < 0) return false

        val attack = kind.size / 10 * (0.5f + animals.temper[slot] / 10)
        val defence = defence(state, ctx, victim)
        val chance = minOf(NatureRates.MOST_HITS, attack / (attack + defence)) * guard(state, victim)
        if (rng.chance(chance)) {
            val harm = minOf(NatureRates.WORST_HIT, NatureRates.HIT_PER_SIZE * kind.size)
            humans.hurt(victim, DeathCause.ACCIDENT, harm)
            humans.wound[victim] = minOf(100f, humans.wound[victim] + harm)
            animals.energy[slot] = minOf(NatureRates.FULL, animals.energy[slot] + NatureRates.HIT_ENERGY)
            ctx.events += SimEvent(
                state.tick,
                EventKind.INJURY,
                actor = humans.id[victim],
                tile = humans.tile[victim],
                tag = DeathCause.ACCIDENT.name,
                actorName = humans.name[victim],
                otherName = kind.name,
            )
        } else {
            val harm = minOf(NatureRates.WORST_DRIVEN_OFF, NatureRates.DRIVEN_OFF * defence)
            animals.health[slot] = maxOf(0f, animals.health[slot] - harm)
        }
        return true
    }

    private fun victimOf(state: SimState, from: Int, reach: Int): Int {
        val humans = state.humans
        var best = -1
        var bestDistance = reach + 1
        for (slot in 0 until humans.count) {
            val distance = distance(state.world.side, from, humans.tile[slot])
            if (distance > bestDistance || !canBeChosen(state, slot)) continue
            if (distance < bestDistance || (best >= 0 && humans.id[slot] < humans.id[best])) {
                best = slot
                bestDistance = distance
            }
        }
        return best
    }

    private fun canBeChosen(state: SimState, slot: Int): Boolean {
        val humans = state.humans
        val t = humans.tile[slot]
        return isPresent(state, slot) &&
            days(state, slot) >= NatureRates.VICTIM_AGE * Limits.DAYS_PER_YEAR &&
            isLand(state, t) &&
            !(humans.home[slot] == t && state.world.siteType[t].toInt() in HOMES)
    }

    /** The power of the victim and half that of the grown people beside them. */
    private fun defence(state: SimState, ctx: SimContext, victim: Int): Float {
        val humans = state.humans
        var help = 0f
        for (slot in 0 until humans.count) {
            if (slot == victim || !isPresent(state, slot)) continue
            if (distance(state.world.side, humans.tile[slot], humans.tile[victim]) > NatureRates.HELP_RANGE) continue
            if (days(state, slot) >= NatureRates.HELPER_AGE * Limits.DAYS_PER_YEAR) help += power(state, ctx, slot)
        }
        return power(state, ctx, victim) + NatureRates.HELP_SHARE * minOf(NatureRates.MOST_HELP, help)
    }

    private fun power(state: SimState, ctx: SimContext, slot: Int): Float {
        val arms = if (knowsArms(state, slot)) bestEffect.of(state, slot, Mode.ARM, ctx) else 0f
        val strength = state.humans.traits[slot * Trait.entries.size + Trait.STRENGTH.ordinal]
        return strength * bodyFactor(state, slot) * (1 + arms)
    }

    /** What guards and walls leave of the chance to hit someone who is near home. */
    private fun guard(state: SimState, victim: Int): Float {
        val side = state.world.side
        val town = state.settlement(state.humans.settlement[victim]) ?: return 1f
        if (distance(side, state.humans.tile[victim], town.home) > NatureRates.GUARD_RANGE) return 1f
        var guard = town.aid[Aid.GUARD.ordinal]
        forSquare(side, town.home, NatureRates.GUARD_RANGE) { t ->
            if (state.world.siteType[t].toInt() == SiteType.WALL.ordinal) guard = maxOf(guard, state.world.siteLevel[t].toFloat())
        }
        return 1 / (1 + NatureRates.GUARDING * guard)
    }

    companion object {
        private val HOMES = SiteType.HUT.ordinal..SiteType.TOWER.ordinal

        /** Alive and not off the world. */
        fun isPresent(state: SimState, slot: Int): Boolean = state.humans.health[slot] > 0 && state.humans.awayUntil[slot] <= state.tick

        private const val KNOWN_LONGS = 6

        private fun days(state: SimState, slot: Int): Int = state.tick - state.humans.bornTick[slot]

        /** Strength of the body by age (spec 4.7). A Perpetual stays as strong as at 30 (spec 7.1). */
        private fun bodyFactor(state: SimState, slot: Int): Float {
            val years = days(state, slot) / Limits.DAYS_PER_YEAR.toFloat()
            val age = if (state.humans.soul[slot] >= 0) minOf(30f, years) else years
            return when {
                age < 18 -> age / 18
                age <= 40 -> 1f
                age <= 90 -> 1 - 0.5f * (age - 40) / 50
                else -> maxOf(0.3f, 0.5f - 0.2f * (age - 90) / 20)
            }
        }
    }
}
