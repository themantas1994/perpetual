package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/**
 * ELECTRIC: a settlement builds one power works, and then one a day runs it with each action, which keeps it powered for 30 days.
 * A generator wants a river, coal or oil; a reactor wants uranium; sun, wind, fusion, wires and batteries want nothing.
 */
internal class PowerRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean = if (works(s, town) >= 0) {
        !day.isDone(town, a.index) && feedFor(s, slot, s.settlements[town], a, ctx) >= 0
    } else {
        day.job(s, town, day.facts.jobKind[a.index]) != null || freeSpot(s, town) >= 0
    }

    private fun works(s: SimState, town: Int): TileIndex = day.site(s, town, CraftDay.WORKS, SiteType.POWER_WORKS)

    /** [FREE], [URANIUM] or the fuel to burn, -1 if it cannot run. */
    private fun feedFor(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Int = when (day.facts.variant[a.index]) {
        CraftFacts.GENERATOR -> when {
            isInReach(s, slot, town.home, ResourceTag.RIVER, ctx) -> FREE
            has(town, Good.COAL, CraftRates.FUEL) -> Good.COAL.ordinal
            has(town, Good.OIL, CraftRates.FUEL) -> Good.OIL.ordinal
            else -> -1
        }

        CraftFacts.REACTOR -> if (isInReach(s, slot, town.home, ResourceTag.URANIUM, ctx)) URANIUM else -1

        else -> FREE
    }

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val works = works(s, town)
        if (works >= 0) return works
        return day.job(s, town, day.facts.jobKind[a.index])?.tile ?: freeSpot(s, town)
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val works = works(s, town)
        if (works >= 0) {
            run(s, slot, town, home, works, a, e, ctx)
            return
        }
        val kind = day.facts.jobKind[a.index]
        var job = day.job(s, town, kind)
        if (job == null) {
            var t = freeSpot(s, town)
            if (t >= 0 && hasJob(s, t)) {
                day.places[town * CraftDay.PLACE_KINDS + CraftDay.SPOT] = CraftDay.UNKNOWN
                t = freeSpot(s, town)
            }
            if (t < 0) return
            job = day.addJob(s, town, kind, t, a.index, CraftRates.WORKS_DAYS)
        }
        if (!isLand(s, job.tile) || !isClear(s, job.tile)) {
            day.removeJob(s, town, kind)
            return
        }
        job.workLeft -= e * (1 + home.aid[Aid.BUILDING.ordinal]) * (1 + home.aid[Aid.CREDIT.ordinal])
        if (job.workLeft > DONE) return
        day.removeJob(s, town, kind)
        makeSite(s, job.tile, SiteType.POWER_WORKS, levelOf(e))
        day.sites[town * CraftDay.SITE_KINDS + CraftDay.WORKS] = job.tile
        run(s, slot, town, home, job.tile, a, e, ctx)
    }

    /** A day of running the works at [t]. */
    private fun run(s: SimState, slot: Int, town: Int, home: Settlement, t: TileIndex, a: ActionDef, e: Float, ctx: SimContext) {
        val feed = feedFor(s, slot, home, a, ctx)
        if (feed < 0 || day.isDone(town, a.index)) return
        day.setDone(town, a.index)
        s.world.powered[t] = CraftRates.POWERED_DAYS.toByte()
        home.raise(Aid.MACHINES, CraftRates.POWER_PER_E * e)
        if (feed == URANIUM) {
            if (day.foul(t)) {
                val dirt = byChance(ctx.rng(Stream.BEHAVIOUR), CraftRates.URANIUM_TAINT)
                s.world.taint[t] = minOf(FULL, s.world.taint[t] + dirt).toByte()
            }
        } else if (feed != FREE) {
            burn(home, feed)
            pollute(s, t, ctx)
        }
    }

    private companion object {
        const val FREE = 2000
        const val URANIUM = 2001
    }
}
