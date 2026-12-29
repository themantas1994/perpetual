package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream

/**
 * What a settlement does as a whole at the end of the day (spec 4.4, 4.8): people found, join, split, move and leave settlements,
 * stores spoil, the help of the day comes into force, everyone gets a bed, and fields, homes and walls age.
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
        homes.assign(state, day)
        sites.age(state, rng)
        removeJobs(state)
    }

    /** Work that is finished, or that a settlement began which is no more. */
    private fun removeJobs(s: SimState) {
        for (i in s.jobs.indices.reversed()) {
            if (s.jobs[i].workLeft <= 0f || s.settlement(s.jobs[i].settlement) == null) s.jobs.removeAt(i)
        }
    }
}
