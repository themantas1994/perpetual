package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.humans.mindAt

/**
 * What a settlement does as a whole at the end of the day (spec 4.4, 4.8): people found, join, split, move and leave settlements,
 * stores spoil, the help of the day comes into force, everyone gets a bed, those who have lived there long enough speak its language
 * (spec 4.16), and fields, homes and walls age.
 */
class SettlementSystem internal constructor(parts: OtherParts) : SimSystem {
    constructor() : this(BuiltParts)

    override val name: String = "settlements"

    private val founding = Founding(parts)
    private val stores = Stores()
    private val homes = Homes()
    private val sites = Sites()

    override fun update(state: SimState, ctx: SimContext) {
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val day = dayOf(state)
        for (g in 0 until day.groups) {
            stores.endDay(state, day, g, ctx, rng)
            day.town(g).turnDay(state.tick)
        }
        if (founding.update(state, day, ctx, rng)) day.read(state)
        learnLanguages(state, day)
        homes.assign(state, day)
        sites.age(state, rng)
        removeJobs(state)
    }

    /**
     * Whoever has been a member for 5 years speaks the language of the settlement, so a child born there does at 5. Founders spoke it
     * at once. Each settlement looks at its members once in 30 days. Nobody ever forgets a language.
     */
    private fun learnLanguages(s: SimState, day: Day) {
        val h = s.humans
        for (g in 0 until day.groups) {
            val town = day.town(g)
            if ((s.tick + town.id) % SettlementRates.LANGUAGE_EVERY != 0) continue
            for (i in day.memberStart[g] until day.memberStart[g + 1]) {
                val slot = day.members[i]
                if (s.tick - h.settledTick[slot] < SettlementRates.LANGUAGE_DAYS) continue
                val mind = mindAt(s, slot) ?: continue
                if (town.language !in mind.languages) mind.languages += town.language
            }
        }
    }

    /** Work that is finished, or that a settlement began which is no more. */
    private fun removeJobs(s: SimState) {
        for (i in s.jobs.indices.reversed()) {
            if (s.jobs[i].workLeft <= 0f || s.settlement(s.jobs[i].settlement) == null) s.jobs.removeAt(i)
        }
    }
}
