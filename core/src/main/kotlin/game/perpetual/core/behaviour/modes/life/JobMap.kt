package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * Where the unfinished work is, so that nothing has to go through `SimState.jobs` to ask. Any job that starts changes the last of
 * the list, and any that ends changes its length or the last, so those two tell when to read it again.
 */
internal class JobMap {
    private var stamp = 0
    private var size = -1
    private var last: Job? = null

    /** By tile, the number of the reading under which there is a job there. */
    private var onTile = IntArray(0)

    /** By settlement position and action, the position in `SimState.jobs` of the first unfinished job, and its reading. */
    private var first = IntArray(0)
    private var firstAt = IntArray(0)

    /** By settlement position, the first unfinished home or water work, and its reading. */
    private var builder = IntArray(0)
    private var builderAt = IntArray(0)
    private var reading = 0

    /** How many actions the tree had at that reading. */
    private var actions = 0

    fun sync(s: SimState, tally: Tally) {
        val count = s.jobs.size
        val tail = if (count == 0) null else s.jobs[count - 1]
        if (stamp == tally.index && size == count && last === tail) return
        stamp = tally.index
        size = count
        last = tail
        read(s, tally)
    }

    private fun read(s: SimState, tally: Tally) {
        reading++
        actions = s.tree.actions.size
        val towns = s.settlements.size
        if (onTile.size < s.world.tiles) onTile = IntArray(s.world.tiles)
        if (first.size < towns * actions) {
            first = IntArray(towns * actions * 2)
            firstAt = IntArray(towns * actions * 2)
        }
        if (builder.size < towns) {
            builder = IntArray(towns * 2)
            builderAt = IntArray(towns * 2)
        }
        for (i in 0 until s.jobs.size) {
            val job = s.jobs[i]
            onTile[job.tile] = reading
            if (job.workLeft <= 0f) continue
            val g = tally.position(s, job.settlement)
            if (g < 0) continue
            val at = g * actions + job.action
            if (firstAt[at] != reading) {
                firstAt[at] = reading
                first[at] = i
            }
            val mode = s.tree.actions[job.action].mode
            if ((mode == Mode.BUILD_HOME || mode == Mode.SUPPLY_WATER) && builderAt[g] != reading) {
                builderAt[g] = reading
                builder[g] = i
            }
        }
    }

    fun isOn(t: TileIndex): Boolean = onTile[t] == reading

    /** The unfinished work of this action in the settlement at [g]. There is one at a time, which everyone builds at. */
    fun of(s: SimState, g: Int, action: ActionDef): Job? {
        val at = g * actions + action.index
        return if (firstAt[at] == reading) s.jobs[first[at]] else null
    }

    /** The first unfinished home or water work of the settlement at [g]. */
    fun building(s: SimState, g: Int): Job? = if (builderAt[g] == reading) s.jobs[builder[g]] else null

    fun start(s: SimState, town: Settlement, action: ActionDef, t: TileIndex, days: Float, tally: Tally): Job {
        val job = Job(t, action.index, town.id, days)
        s.jobs += job
        sync(s, tally)
        return job
    }

    fun end(s: SimState, job: Job, tally: Tally) {
        s.jobs.remove(job)
        sync(s, tally)
    }

    /** A day of work of effect [e] on a building, which helpers and lenders speed up. True when it is finished, and then it is gone. */
    fun build(s: SimState, town: Settlement, job: Job, e: Float, tally: Tally): Boolean {
        job.workLeft -= e * (1 + town.aid[Aid.BUILDING.ordinal]) * (1 + town.aid[Aid.CREDIT.ordinal])
        if (job.workLeft > DONE) return false
        end(s, job, tally)
        return true
    }

    private companion object {
        const val DONE = 0.001f
    }
}
