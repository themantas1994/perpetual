package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream

/**
 * A mission: its oil and bauxite leave the store when it is begun, and 50 people-days later it succeeds or fails. The crew are the
 * last three who worked at it on the day it ends. There is no event of its own for a mission, so a success is a kept JOURNEY whose
 * tag is the action.
 */
internal class SpaceRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean =
        day.job(s, town, day.facts.jobKind[a.index]) != null || hasCargo(s.settlements[town])

    private fun hasCargo(town: Settlement): Boolean =
        has(town, Good.OIL, CraftRates.MISSION_OIL) && has(town, Good.BAUXITE, CraftRates.MISSION_BAUXITE)

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val kind = day.facts.jobKind[a.index]
        var job = day.job(s, town, kind)
        if (job == null) {
            if (!hasCargo(home)) return
            take(home, Good.OIL, CraftRates.MISSION_OIL)
            take(home, Good.BAUXITE, CraftRates.MISSION_BAUXITE)
            job = day.addJob(s, town, kind, home.home, a.index, CraftRates.MISSION_DAYS)
        }
        val mission = day.facts.mission[a.index]
        day.joinCrew(town, mission, s.humans.id[slot])
        job.workLeft -= 1f
        if (job.workLeft > DONE) return
        day.removeJob(s, town, kind)
        end(s, slot, town, home, a, e, ctx)
    }

    private fun end(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val chance = minOf(CraftRates.MISSION_MOST, CraftRates.MISSION_BASE + CraftRates.MISSION_PER_E * e)
        val success = ctx.rng(Stream.BEHAVIOUR).chance(chance)
        val crewed = a.id == "crewOrbit" || a.id == "voyage"
        val mission = day.facts.mission[a.index]
        for (place in 0 until CraftRates.CREW) {
            val one = h.slotOf(day.crewAt(town, mission, place))
            if (one < 0) continue
            if (success) {
                h.studyDays[one] += CraftRates.MISSION_STUDY
            } else if (crewed) {
                h.hurt(one, DeathCause.ACCIDENT, LOST)
            }
        }
        // Another mission of the day starts with a crew of its own
        day.clearCrew(town, mission)
        if (!success) return
        if (a.id == "mineSpace") {
            give(home, Good.IRON, CraftRates.MISSION_IRON)
            give(home, Good.PRECIOUS_METAL, CraftRates.MISSION_PRECIOUS)
        }
        ctx.events += SimEvent(
            s.tick,
            EventKind.JOURNEY,
            actor = h.id[slot],
            tile = home.home,
            tag = a.id,
            actorName = h.name[slot],
            keep = true,
        )
    }

    private companion object {
        const val LOST = 1000f
    }
}
