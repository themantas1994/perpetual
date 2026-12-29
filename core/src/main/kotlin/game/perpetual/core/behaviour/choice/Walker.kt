package game.perpetual.core.behaviour

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * Moves people over the map (spec 4.5): straight towards the target while the way is clear, else round what is in it with a search
 * of 24 steps. The search starts anew each day from where they are, so nobody walks to and fro before an obstacle.
 *
 * Everything held here is scratch space or belongs to the person who moves at the moment.
 */
internal class Walker(private val parts: OtherParts) {
    enum class Outcome { ARRIVED, ON_THE_WAY, LOST }

    private val joined = JoinedLand()
    private val ways = WaysTo()

    // The person who moves
    private var walker = -1
    private var landSpeed = 1f
    private var waterSpeed = 0f
    private var waterRange = 0
    private var detour = BehaviourRates.DETOUR

    /** The longest way round that they find: everyone knows the way home as if they had a map of it. */
    private var longest = BehaviourRates.DETOUR

    /** Whether the last move went over water, and whether it was faster than on foot. */
    var crossedWater = false
        private set
    val rides: Boolean get() = landSpeed > 1f

    /** While they flee a fire or a flood, both are in the way no more. */
    private var escaping = false

    private var side = 0
    private var route = IntArray(BehaviourRates.DETOUR_WITH_MAP + 1)
    private var steps = 0

    /** Whether the route ends where they want to be, and not only nearer to it. */
    private var complete = false

    // The search: when a tile was seen (by the number of the search), the tile before it, and the tiles in the order they were met
    private var search = 0
    private var seen = IntArray(0)
    private var before = IntArray(0)
    private var queue = IntArray(0)

    /** By tile: how far the nearest land is. Worked out on the first day on which somebody could sail, and anew each day. */
    private var landDistance = ByteArray(0)
    private var landKnown = false

    /** By tile: dry land or a bridge without fire or flood. The same for all who move today, and the search asks for it all the time. */
    private var open = BooleanArray(0)

    fun beginDay(s: SimState) {
        if (side != s.world.side) {
            side = s.world.side
            seen = IntArray(side * side)
            before = IntArray(side * side)
            queue = IntArray(side * side)
            open = BooleanArray(side * side)
            search = 0
        }
        for (t in open.indices) open[t] = canStandOn(s, t)
        joined.beginDay(s)
        ways.beginDay(side, open)
        walker = -1
        landKnown = false
    }

    /** Whether they are where they can work on [target]: [within] so many tiles of it, or beside it if nobody can stand there. */
    fun isThere(s: SimState, slot: Int, target: TileIndex, within: Int = 0): Boolean = isAt(s, s.humans.tile[slot], target, within)

    private fun isAt(s: SimState, from: TileIndex, target: TileIndex, within: Int): Boolean {
        val away = distance(side, from, target)
        return away <= within || (away == 1 && !open[target])
    }

    /** Tiles of plain ground that they walk or ride in a day. */
    fun dailyTiles(s: SimState, slot: Int, ctx: SimContext): Float {
        prepare(s, slot, ctx)
        return BehaviourRates.TILES_A_DAY * landSpeed
    }

    fun hasMap(s: SimState, slot: Int): Boolean = anyKnown(s.humans.known, slot * KNOWN_WORDS, factsOf(s.tree).mapNodes, 0)

    /** Whether there is a way to [target]. Of one further off than a search goes, only that there is a way nearer to it. */
    fun canReach(s: SimState, slot: Int, target: TileIndex, ctx: SimContext, within: Int = 0): Boolean {
        prepare(s, slot, ctx)
        longest = detour
        if (isThere(s, slot, target, within)) return true
        // Coming nearer is no use to them, unless it is too far to see the whole way
        findRoute(s, s.humans.tile[slot], target, within, orNearer = false)
        return complete || (steps > 0 && distance(side, s.humans.tile[slot], target) > detour)
    }

    /** Whether they can be on [target] before the day ends. */
    fun canReachToday(s: SimState, slot: Int, target: TileIndex, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        longest = detour
        if (s.humans.tile[slot] == target) return true
        findRoute(s, s.humans.tile[slot], target, 0, orNearer = false)
        if (!complete || route[steps - 1] != target) return false
        var days = 0f
        for (i in 0 until steps) days += cost(s, route[i])
        return days <= 1 + ROUNDING
    }

    /**
     * Whether they get to their [home] in the end, going as far as each search brings them. It takes more time than [canReach] and also
     * finds ways of more than 24 steps round what is between.
     */
    fun getsHome(s: SimState, slot: Int, home: TileIndex, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        longest = BehaviourRates.DETOUR_WITH_MAP
        return leadsTo(s, s.humans.tile[slot], home, ctx, Int.MAX_VALUE)
    }

    /** The same for a whole band on foot that leaves from [from], over no more than [mostDry] tiles on end without water near them. */
    fun leadsOnFoot(s: SimState, from: TileIndex, target: TileIndex, ctx: SimContext, mostDry: Int): Boolean {
        walker = -1
        landSpeed = 1f
        waterSpeed = 0f
        detour = BehaviourRates.DETOUR
        longest = detour
        return leadsTo(s, from, target, ctx, mostDry)
    }

    private fun leadsTo(s: SimState, from: TileIndex, target: TileIndex, ctx: SimContext, mostDry: Int): Boolean {
        var here = from
        var dry = 0
        repeat(BehaviourRates.DETOURS) {
            if (isAt(s, here, target, 0)) return true
            findRoute(s, here, target, 0, orNearer = true)
            if (mostDry < Int.MAX_VALUE) {
                for (i in 0 until steps) {
                    val far = ctx.resources.distance(ResourceTag.FRESH_WATER, route[i]) > BehaviourRates.WATER_RANGE
                    dry = if (far) dry + 1 else 0
                    if (dry > mostDry) return false
                }
            }
            if (complete) return true
            if (steps == 0) return false
            here = route[steps - 1]
        }
        return false
    }

    /** One day towards [target], or towards their home. */
    fun go(s: SimState, slot: Int, target: TileIndex, ctx: SimContext, within: Int = 0, isHome: Boolean = false): Outcome {
        prepare(s, slot, ctx)
        longest = if (isHome) BehaviourRates.DETOUR_WITH_MAP else detour
        crossedWater = false
        if (isThere(s, slot, target, within)) return Outcome.ARRIVED
        findRoute(s, s.humans.tile[slot], target, within, orNearer = true)
        if (steps == 0) return Outcome.LOST
        follow(s, slot)
        return if (isThere(s, slot, target, within)) Outcome.ARRIVED else Outcome.ON_THE_WAY
    }

    /** A day straight away from [danger]. False, with nothing done, if every way out is nearer to it or closed. */
    fun fleeFrom(s: SimState, slot: Int, danger: TileIndex, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        crossedWater = false
        steps = 0
        var here = s.humans.tile[slot]
        var days = 0f
        while (steps < route.size && days < 1f) {
            var best = -1
            var furthest = nearness(here, danger)
            forNeighbours(here) { next ->
                val away = nearness(next, danger)
                if (away > furthest && isWay(s, here, next)) {
                    furthest = away
                    best = next
                }
            }
            if (best < 0) break
            here = best
            days += cost(s, here)
            route[steps++] = here
        }
        if (steps == 0) return false
        follow(s, slot)
        return true
    }

    /** A day out of the fire or the flood they stand in, by the shortest way to a tile that has neither. */
    fun escape(s: SimState, slot: Int, ctx: SimContext) {
        prepare(s, slot, ctx)
        crossedWater = false
        escaping = true
        seek(s, s.humans.tile[slot], -1, 0)
        if (steps > 0) follow(s, slot)
        escaping = false
    }

    /** Brings someone who is in the water with nothing to cross it to land within 3 tiles, or drowns them (spec 2.12). */
    fun swim(s: SimState, slot: Int) {
        val land = nearestLand(s, s.humans.tile[slot], BehaviourRates.SWIM_RANGE)
        if (land < 0) {
            s.humans.hurt(slot, DeathCause.ACCIDENT, BehaviourRates.SUDDEN_DEATH)
        } else {
            s.humans.tile[slot] = land
        }
    }

    fun canSail(s: SimState, slot: Int, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        return waterSpeed > 0f
    }

    /** The land nearest to [from], the lowest index among equals, -1 for none within [range]. */
    fun nearestLand(s: SimState, from: TileIndex, range: Int): TileIndex {
        for (away in 0..range) {
            for (y in maxOf(0, from / side - away)..minOf(side - 1, from / side + away)) {
                for (x in maxOf(0, from % side - away)..minOf(side - 1, from % side + away)) {
                    if (s.world.water[y * side + x] == NOTHING) return y * side + x
                }
            }
        }
        return -1
    }

    private fun prepare(s: SimState, slot: Int, ctx: SimContext) {
        if (walker == slot) return
        walker = slot
        val facts = factsOf(s.tree)
        val at = slot * KNOWN_WORDS
        val known = s.humans.known
        landSpeed = if (anyKnown(known, at, facts.modeNodes, Mode.MOVE_FAST.ordinal * KNOWN_WORDS)) {
            maxOf(1f, parts.landSpeedFactor(s, slot, ctx))
        } else {
            1f
        }
        waterSpeed = 0f
        if (anyKnown(known, at, facts.modeNodes, Mode.CROSS_WATER.ordinal * KNOWN_WORDS)) {
            waterSpeed = parts.waterSpeed(s, slot, ctx)
            waterRange = parts.waterRange(s, slot, ctx)
        }
        detour = if (hasMap(s, slot)) BehaviourRates.DETOUR_WITH_MAP else BehaviourRates.DETOUR
    }

    // ---- The ground

    private fun isBridge(s: SimState, t: TileIndex): Boolean = s.world.siteType[t] == BRIDGE

    /** Whether anyone could stand and work here. */
    private fun canStandOn(s: SimState, t: TileIndex): Boolean =
        (s.world.water[t] == NOTHING || isBridge(s, t)) && s.world.fireDays[t] == NOTHING && s.world.floodDays[t] == NOTHING

    private fun isOpen(s: SimState, t: TileIndex): Boolean {
        if (open[t]) return true
        if (!escaping && waterSpeed <= 0f) return false
        val world = s.world
        if (!escaping && (world.fireDays[t] != NOTHING || world.floodDays[t] != NOTHING)) return false
        if (world.water[t] == NOTHING || isBridge(s, t)) return true
        return waterSpeed > 0f && (waterRange >= side || landDistance(s, t) <= waterRange)
    }

    /** Whether a step leads from [from] to its neighbour [to]. Nobody squeezes between two closed tiles that touch at a corner. */
    private fun isWay(s: SimState, from: TileIndex, to: TileIndex): Boolean {
        if (!isOpen(s, to)) return false
        val x = to % side
        val y = to / side
        val fromX = from % side
        val fromY = from / side
        return x == fromX || y == fromY || isOpen(s, fromY * side + x) || isOpen(s, y * side + fromX)
    }

    /** The part of a day that a step onto [t] takes. */
    private fun cost(s: SimState, t: TileIndex): Float {
        val site = s.world.siteType[t]
        if (s.world.water[t] != NOTHING && site != BRIDGE) return if (waterSpeed > 0f) 1 / waterSpeed else 1f
        val hard = s.world.materials[s.world.material[t].toInt() and 0xFF].hardness >= BehaviourRates.HARD_GROUND
        var tiles = if (hard && site != BRIDGE) BehaviourRates.HARD_GROUND_COST else 1f
        if (site == ROAD) tiles *= BehaviourRates.ROAD_COST
        return tiles / (BehaviourRates.TILES_A_DAY * landSpeed)
    }

    private fun landDistance(s: SimState, t: TileIndex): Int {
        if (!landKnown) measureLand(s)
        return landDistance[t].toInt() and 0xFF
    }

    /** Two passes over the map: each tile is one further from land than its nearest neighbour. */
    private fun measureLand(s: SimState) {
        landKnown = true
        if (landDistance.size != side * side) landDistance = ByteArray(side * side)
        for (t in 0 until side * side) {
            var least = if (s.world.water[t] == NOTHING) 0 else FAR
            if (least > 0) forNeighbours(t) { near -> if (near < t) least = minOf(least, (landDistance[near].toInt() and 0xFF) + 1) }
            landDistance[t] = least.toByte()
        }
        for (t in side * side - 1 downTo 0) {
            var least = landDistance[t].toInt() and 0xFF
            if (least > 0) forNeighbours(t) { near -> if (near > t) least = minOf(least, (landDistance[near].toInt() and 0xFF) + 1) }
            landDistance[t] = least.toByte()
        }
    }

    // ---- The way

    /** Fills [route] with the way to [target], or if they want one that only leads [orNearer] with the way to the nearest tile to it. */
    private fun findRoute(s: SimState, from: TileIndex, target: TileIndex, within: Int, orNearer: Boolean) {
        steps = 0
        var here = from
        while (steps < detour) {
            here = straightOn(s, here, target)
            if (here < 0) break
            route[steps++] = here
            if (isAt(s, here, target, within)) {
                complete = true
                return
            }
        }
        if (here >= 0) {
            // Clear for as far as anyone looks
            complete = false
            return
        }
        // Whoever has only to come near something may do so from their own side of the water
        if (within == 0 && waterSpeed <= 0f && !joined.mayJoin(from, target)) {
            steps = 0
            complete = false
            return
        }
        if (waterSpeed <= 0f && distance(side, from, target) <= longest + within) {
            steps = ways.find(from, target, within, longest, route)
            complete = steps > 0
            if (complete || !orNearer) return
        }
        seek(s, from, target, within)
    }

    /** The next tile on the straight way, -1 if that is closed. */
    private fun straightOn(s: SimState, from: TileIndex, target: TileIndex): TileIndex {
        val dx = (target % side - from % side).coerceIn(-1, 1)
        val dy = (target / side - from / side).coerceIn(-1, 1)
        val next = from + dy * side + dx
        return if (isWay(s, from, next)) next else -1
    }

    /**
     * Looks in every direction for [target], or for safe ground if that is -1, up to [detour] steps away. If it is not there, the
     * route leads to the tile nearest to it, if that is nearer than where they stand.
     */
    private fun seek(s: SimState, from: TileIndex, target: TileIndex, within: Int) {
        search++
        seen[from] = search
        queue[0] = from
        steps = 0
        complete = false
        var next = 0
        var met = 1
        var best = from
        var nearest = if (target < 0) 0 else nearness(from, target)
        var depth = 0
        var ring = 1 // how many of the tiles met are at most this deep
        while (next < met) {
            if (next == ring) {
                ring = met
                if (++depth == detour) break
            }
            val here = queue[next++]
            forNeighbours(here) { t ->
                if (!complete && seen[t] != search && isWay(s, here, t)) {
                    seen[t] = search
                    before[t] = here
                    queue[met++] = t
                    val found = if (target < 0) open[t] else isAt(s, t, target, within)
                    val near = if (target < 0) 0 else nearness(t, target)
                    if (found || near < nearest) {
                        nearest = near
                        best = t
                        complete = found
                    }
                }
            }
            if (complete) break
        }
        // A way that only comes nearer must do so in tiles, or people would shuffle along a bank for ever
        if (!complete && (target < 0 || distance(side, best, target) >= distance(side, from, target))) return
        var t = best
        while (t != from) {
            steps++
            t = before[t]
        }
        t = best
        for (i in steps - 1 downTo 0) {
            route[i] = t
            t = before[t]
        }
    }

    /** Goes along [route] until the day is over, but one tile at least. */
    private fun follow(s: SimState, slot: Int) {
        var left = 1f
        for (i in 0 until steps) {
            val t = route[i]
            val cost = cost(s, t)
            if (i > 0 && cost > left + ROUNDING) return
            left -= cost
            s.humans.tile[slot] = t
            if (s.world.water[t] != NOTHING && !isBridge(s, t)) crossedWater = true
        }
    }

    /** How near two tiles are: first by distance, then by how far off the straight line. */
    private fun nearness(a: TileIndex, b: TileIndex): Int {
        val dx = StrictMath.abs(a % side - b % side)
        val dy = StrictMath.abs(a / side - b / side)
        return maxOf(dx, dy) * 1024 + dx + dy
    }

    private inline fun forNeighbours(t: TileIndex, action: (TileIndex) -> Unit) {
        val x = t % side
        val y = t / side
        for (ny in maxOf(0, y - 1)..minOf(side - 1, y + 1)) {
            for (nx in maxOf(0, x - 1)..minOf(side - 1, x + 1)) if (nx != x || ny != y) action(ny * side + nx)
        }
    }

    private companion object {
        const val NOTHING: Byte = 0
        const val FAR = 254
        const val ROUNDING = 1e-4f
        val BRIDGE = SiteType.BRIDGE.ordinal.toByte()
        val ROAD = SiteType.ROAD.ordinal.toByte()
    }
}
