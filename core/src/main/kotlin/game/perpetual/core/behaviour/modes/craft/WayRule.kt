package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * Roads, bridges and tunnels, one tile at a time. A road goes towards the nearest neighbours, or else out of the village. A bridge
 * crosses a river or a narrow water once, and a tunnel a ridge of hard ground: a settlement does not line its bank with bridges.
 */
internal class WayRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean =
        day.job(s, town, day.facts.jobKind[a.index]) != null || next(s, town, kindOf(a)) >= 0

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex =
        day.job(s, town, day.facts.jobKind[a.index])?.tile ?: next(s, town, kindOf(a))

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val kind = kindOf(a)
        val number = day.facts.jobKind[a.index]
        var job = day.job(s, town, number)
        if (job == null) {
            var t = next(s, town, kind)
            // Somebody else may have begun there since it was looked for
            if (t >= 0 && hasJob(s, t)) {
                day.take(t)
                forget(town, kind)
                t = next(s, town, kind)
                if (t >= 0 && hasJob(s, t)) return
            }
            if (t < 0) return
            job = day.addJob(s, town, number, t, a.index, if (kind == CraftDay.ROAD) CraftRates.ROAD_DAYS else CraftRates.BRIDGE_DAYS)
        }
        if (!fits(s, job.tile, kind)) {
            day.removeJob(s, town, number)
            forget(town, kind)
            return
        }
        job.workLeft -= e * (1 + home.aid[Aid.BUILDING.ordinal]) * (1 + home.aid[Aid.CREDIT.ordinal])
        parts.handle(s, slot, job.tile)
        if (job.workLeft > DONE) return
        day.removeJob(s, town, number)
        makeSite(s, job.tile, if (kind == CraftDay.ROAD) SiteType.ROAD else SiteType.BRIDGE, levelOf(e))
        forget(town, kind)
    }

    private fun kindOf(a: ActionDef): Int = day.facts.variant[a.index]

    private fun forget(town: Int, kind: Int) {
        day.places[town * CraftDay.PLACE_KINDS + kind] = CraftDay.UNKNOWN
    }

    /** The next tile to build on, -1 for none. */
    private fun next(s: SimState, town: Int, kind: Int): TileIndex {
        val at = town * CraftDay.PLACE_KINDS + kind
        val kept = day.places[at]
        if (day.keeps && (kept == CraftDay.NONE || (kept >= 0 && fits(s, kept, kind)))) return kept
        val found = if (kind == CraftDay.ROAD) nextRoad(s, town) else nextCrossing(s, town, kind)
        day.places[at] = found
        return found
    }

    private fun fits(s: SimState, t: TileIndex, kind: Int): Boolean = isClear(s, t) && when (kind) {
        CraftDay.ROAD -> isLand(s, t)
        CraftDay.BRIDGE -> !isLand(s, t)
        else -> isLand(s, t) && isHard(s, t)
    }

    // ---- Roads

    private fun nextRoad(s: SimState, town: Int): TileIndex {
        val side = s.world.side
        val home = s.settlements[town].home
        var neighbour = -1
        var nearest = CraftRates.ROAD_TO_NEIGHBOUR + 1
        for (i in s.settlements.indices) {
            val away = tilesBetween(side, home, s.settlements[i].home)
            if (i != town && away < nearest) {
                neighbour = s.settlements[i].home
                nearest = away
            }
        }
        if (neighbour >= 0) {
            var t = home
            while (true) {
                t += (neighbour / side - t / side).coerceIn(-1, 1) * side + (neighbour % side - t % side).coerceIn(-1, 1)
                if (t == neighbour || !isLand(s, t)) break
                if (isClear(s, t) && !day.isTaken(s, t)) return t
            }
        }
        for (way in 0 until WAYS) {
            val dx = if (way == 0) {
                1
            } else if (way == 1) {
                -1
            } else {
                0
            }
            val dy = if (way == 2) {
                1
            } else if (way == 3) {
                -1
            } else {
                0
            }
            for (i in 1..CraftRates.ROAD_LENGTH) {
                val x = home % side + dx * i
                val y = home / side + dy * i
                if (x !in 0 until side || y !in 0 until side || !isLand(s, y * side + x)) break
                if (isClear(s, y * side + x) && !day.isTaken(s, y * side + x)) return y * side + x
            }
        }
        return -1
    }

    // ---- Bridges and tunnels

    private fun isHard(s: SimState, t: TileIndex): Boolean =
        s.world.materials[s.world.material[t].toInt() and 0xFF].hardness >= CraftRates.HARD_GROUND

    /** What a crossing of this kind goes over. */
    private fun isBarrier(s: SimState, t: TileIndex, kind: Int): Boolean =
        if (kind == CraftDay.BRIDGE) !isLand(s, t) else isLand(s, t) && isHard(s, t)

    private fun isCrossing(s: SimState, t: TileIndex, kind: Int): Boolean = isSite(s, t, SiteType.BRIDGE) && isBarrier(s, t, kind)

    /**
     * The nearest tile within range of home for a crossing: the next of one that was begun, or if there is none the first of a new
     * one. One look at each tile finds both.
     */
    private fun nextCrossing(s: SimState, town: Int, kind: Int): TileIndex {
        val side = s.world.side
        val home = s.settlements[town].home
        val x = home % side
        val y = home / side
        val range = CraftRates.CROSSING_RANGE
        var begun = false
        var next = -1
        var fresh = -1
        var nextAway = Int.MAX_VALUE
        var freshAway = Int.MAX_VALUE
        for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
            for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) {
                val t = ny * side + nx
                if (!isBarrier(s, t, kind)) continue
                if (isSite(s, t, SiteType.BRIDGE)) {
                    begun = true
                    continue
                }
                val dx = StrictMath.abs(nx - x)
                val dy = StrictMath.abs(ny - y)
                // Nearest first, the straightest of equals
                val away = maxOf(dx, dy) * RING + dx + dy
                if ((away >= nextAway && away >= freshAway) || !fits(s, t, kind)) continue
                if (away < nextAway && goesOn(s, t, kind) && !day.isTaken(s, t)) {
                    next = t
                    nextAway = away
                }
                if (!begun && away < freshAway && (spans(s, t, kind, 1) || spans(s, t, kind, side)) && !day.isTaken(s, t)) {
                    fresh = t
                    freshAway = away
                }
            }
        }
        return if (begun) next else fresh
    }

    /** Whether [t] is the next tile of a crossing that was begun. */
    private fun goesOn(s: SimState, t: TileIndex, kind: Int): Boolean {
        val side = s.world.side
        val x = t % side
        val y = t / side
        val across = (x > 0 && isCrossing(s, t - 1, kind)) || (x < side - 1 && isCrossing(s, t + 1, kind))
        if (across && spans(s, t, kind, 1)) return true
        val along = (y > 0 && isCrossing(s, t - side, kind)) || (y < side - 1 && isCrossing(s, t + side, kind))
        return along && spans(s, t, kind, side)
    }

    /** Whether open ground lies on both sides of [t] along the line of [step], with no more than the span between. */
    private fun spans(s: SimState, t: TileIndex, kind: Int, step: Int): Boolean {
        val one = run(s, t, kind, step)
        val other = run(s, t, kind, -step)
        return one >= 0 && other >= 0 && one + other + 1 <= CraftRates.SPAN
    }

    /** How many tiles of the barrier lie beyond [t] before open ground, -1 if none is met. */
    private fun run(s: SimState, t: TileIndex, kind: Int, step: Int): Int {
        val side = s.world.side
        var at = t
        for (i in 0 until CraftRates.SPAN) {
            val next = at + step
            val wraps = (step == 1 || step == -1) && next / side != at / side
            if (next < 0 || next >= s.world.tiles || wraps) return -1
            at = next
            if (!isBarrier(s, at, kind)) return if (isLand(s, at)) i else -1
        }
        return -1
    }

    private companion object {
        const val WAYS = 4
        const val RING = 1000
    }
}
