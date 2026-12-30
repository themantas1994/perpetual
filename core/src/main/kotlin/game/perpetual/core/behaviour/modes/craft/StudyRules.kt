package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** STUDY: study days, which raise a person's chance of discovery. It can be done anywhere by anyone. */
internal open class StudyRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = true

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        s.humans.studyDays[slot] += e
    }
}

/** COMPUTE: study twice as fast, and machine power for the settlement. */
internal class ComputeRule(parts: CraftParts, day: CraftDay) : StudyRule(parts, day) {
    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        s.humans.studyDays[slot] += CraftRates.COMPUTE_STUDY * e
        val town = townOf(s, slot)
        if (town >= 0) s.settlements[town].raise(Aid.MACHINES, e)
    }
}
