package game.perpetual.core.behaviour

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.growthFactor

/**
 * Stands in for nature and for `LifecycleSystem` in long runs: plants grow back, needs rise and cost health as in spec 4.3, and
 * those at health 0 die. With [births], each woman of 18 to 45 has a child now and then.
 */
class LittleLife(private val births: Boolean = false) : SimSystem {
    override val name = "little life"
    val deaths = java.util.TreeMap<String, Int>()

    override fun update(state: SimState, ctx: SimContext) {
        val rng = ctx.rng(Stream.NATURE)
        val side = state.world.side
        for (y in state.tick % 10 until side step 10) {
            for (t in y * side until (y + 1) * side) {
                val room = growthFactor(state, t) * 100
                for (p in state.plantSpecies) {
                    val at = t * Limits.MAX_PLANT_SPECIES + p.id
                    val b = state.plants[at]
                    if (b > 0) {
                        val more = p.growth * (room / 100) * b * (1 - b / maxOf(1f, room))
                        state.plants[at] = (b + byChance(rng, maxOf(0f, more))).coerceIn(0, 100).toByte()
                    } else if (room > 30 && rng.chance(0.002f)) {
                        state.plants[at] = 2
                    }
                }
            }
        }
        val h = state.humans
        for (slot in 0 until h.count) if (h.health[slot] > 0) needs(state, slot)
        for (slot in h.count - 1 downTo 0) {
            if (h.health[slot] > 0) continue
            val first = slot * DeathCause.entries.size
            val cause = DeathCause.entries.maxBy { h.harm[first + it.ordinal] }
            deaths.merge(cause.name, 1, Int::plus)
            ctx.events += SimEvent(state.tick, EventKind.DEATH, h.id[slot], tile = h.tile[slot], tag = cause.name)
            state.minds.remove(h.id[slot])
            h.remove(slot)
        }
        if (births) bear(state, ctx)
    }

    private fun needs(s: SimState, slot: Int) {
        val h = s.humans
        fun up(need: Need, by: Float) = h.need(slot, need, (h.need(slot, need) + by).coerceIn(0f, 100f))
        val town = s.settlement(h.settlement[slot])
        val atHome = town != null && apart(s, h.tile[slot], town.home) <= 5
        val rests = h.doing[slot].toInt() == Instinct.SLEEP.ordinal
        up(Need.HUNGER, 14f)
        up(Need.THIRST, 34f)
        up(Need.FATIGUE, if (atHome || rests) -10f else 25f)
        val home = h.home[slot]
        val warm = (if (home >= 0) floatArrayOf(0f, 1f, 2f, 2.5f, 3f, 4f)[s.world.siteType[home].toInt().coerceAtMost(5)] else 0f) +
            h.clothing[slot] + if (town != null && atHome && town.hearthLit) 1.5f else 0f
        val lacks = h.tolerance[slot * 5] - (effectiveWarmth(s, h.tile[slot]) + warm)
        up(Need.COLD, if (lacks > 0) lacks * 15 else -40f)
        val harms = listOf(Need.HUNGER to 3f, Need.THIRST to 30f, Need.FATIGUE to 2f, Need.COLD to 8f)
        for ((need, harm) in harms) {
            if (h.need(slot, need) < 100f) continue
            val cause = when (need) {
                Need.HUNGER -> DeathCause.HUNGER
                Need.THIRST -> DeathCause.THIRST
                Need.COLD -> DeathCause.COLD
                else -> DeathCause.ACCIDENT
            }
            h.hurt(slot, cause, harm)
        }
        if ((0 until 5).all { h.needs[slot * 5 + it] <= 70f }) {
            h.health[slot] = minOf(100f, h.health[slot] + 1 + 2 * h.traits[slot * 8 + Trait.ENDURANCE.ordinal])
        }
        if (s.tick - h.bornTick[slot] > 70 * YEAR) h.hurt(slot, DeathCause.AGE, 1000f)
    }

    private fun bear(s: SimState, ctx: SimContext) {
        val h = s.humans
        val rng = ctx.rng(Stream.LIFECYCLE)
        for (slot in 0 until h.count) {
            val years = (s.tick - h.bornTick[slot]) / YEAR
            if (h.sex[slot].toInt() != 0 || years !in 18..45 || h.need(slot, Need.HUNGER) > 50f || h.count >= 2000) continue
            if (!rng.chance(0.25f / YEAR)) continue
            val town = s.settlement(h.settlement[slot])
            val mother = h.id[slot]
            s.person(h.tile[slot], town) {
                bornTick[it] = s.tick
                this.mother[it] = mother
                sex[it] = rng.int(2).toByte()
                for (t in 0 until 8) traits[it * 8 + t] = rng.normal(0.5f, 0.15f).coerceIn(0f, 1f)
            }
        }
    }
}
