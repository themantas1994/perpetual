package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** The unfinished work of this action in [town]. There is one at a time, which everyone builds at. */
internal fun jobOf(s: SimState, town: Settlement, a: ActionDef): Job? {
    for (job in s.jobs) if (job.settlement == town.id && job.action == a.index && job.workLeft > 0f) return job
    return null
}

internal fun start(s: SimState, town: Settlement, a: ActionDef, t: TileIndex, days: Float): Job =
    Job(t, a.index, town.id, days).also { s.jobs += it }

/** A day of work of effect [e] on a building, which helpers and lenders speed up. True when it is finished, and then it is gone. */
internal fun build(s: SimState, town: Settlement, job: Job, e: Float): Boolean {
    job.workLeft -= e * (1 + town.aid[Aid.BUILDING.ordinal]) * (1 + town.aid[Aid.CREDIT.ordinal])
    if (job.workLeft > DONE) return false
    s.jobs.remove(job)
    return true
}

private const val DONE = 0.001f
