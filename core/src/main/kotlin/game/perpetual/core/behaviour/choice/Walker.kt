package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * Moves people over the map (spec 4.5): straight towards the target while the way is clear, else round what is in it with a search
 * of 24 steps, which the way home does without. The search starts anew each day from where they are, and of ways of the same length
 * it takes the straightest, so a walk that is looked at beforehand is the walk that is taken.
 *
 * Everything held here is scratch space or belongs to the person who moves at the moment.
 */
internal class Walker(private val parts: OtherParts) {
    enum class Outcome { ARRIVED, ON_THE_WAY, LOST }

    private val joined = JoinedLand()
    private val ways = WaysTo(BehaviourRates.DETOUR, kept = 128)
    private val longWays = WaysTo(BehaviourRates.DETOUR_WITH_MAP, kept = 32)
    private val waysHome = WaysHome()

    // The person who moves
    private var walker = -1
    private var askedState: SimState? = null
    private var askedContext: SimContext? = null
    private var isLandKnown = true
    private var isWaterKnown = true
    private var waterRange = 0

    /** What carts and boats give them. Both are costly to work out and seldom matter, so that is done when they are first asked for. */
    private var landSpeed = 1f
        get() {
            if (!isLandKnown) {
                isLandKnown = true
                field = maxOf(1f, parts.landSpeedFactor(checkNotNull(askedState), walker, checkNotNull(askedContext)))
            }
            return field
        }
    private var waterSpeed = 0f
        get() {
            if (!isWaterKnown) {
                isWaterKnown = true
                field = parts.waterSpeed(checkNotNull(askedState), walker, checkNotNull(askedContext))
                waterRange = parts.waterRange(checkNotNull(askedState), walker, checkNotNull(askedContext))
            }
            return field
        }
    private var detour = BehaviourRates.DETOUR

    /** The longest way round that they find. */
    private var longest = BehaviourRates.DETOUR

    /** Whether they go home: everyone knows that way as if they had a map of it, however long it is. */
    private var isHomeward = false

    /** Whether the last move went over water, and whether it was faster than on foot. */
    var crossedWater = false
        private set

    /** Whether a cart made today faster than on foot. Its speed is not worked out for a way that a day on foot is enough for. */
    val rides: Boolean get() = isLandKnown && landSpeed > 1f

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

    private val shore = Shore()

    /** Dry land and bridges without fire or flood, and the steps between them. The same for all who move today. */
    private val map = StepMap()
    private val open: BooleanArray get() = map.open

    /** The last way that was found whole or clear: whose it was, from where to where, and how they looked. */
    private var foundFrom = -1
    private var foundTarget = -1
    private var foundWithin = 0
    private var foundLongest = 0
    private var foundHomeward = false

    fun beginDay(s: SimState) {
        if (side != s.world.side) {
            side = s.world.side
            seen = IntArray(side * side)
            before = IntArray(side * side)
            queue = IntArray(side * side)
            search = 0
        }
        map.beginDay(s)
        joined.beginDay(s)
        ways.beginDay(side, map)
        longWays.beginDay(side, map)
        waysHome.beginDay(side, map)
        walker = -1
        foundFrom = -1
        shore.beginDay()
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
        goOut()
        if (isThere(s, slot, target, within)) return true
        // Coming nearer is no use to them, unless it is too far to see the whole way
        findRoute(s, s.humans.tile[slot], target, within, orNearer = false)
        return complete || (steps > 0 && distance(side, s.humans.tile[slot], target) > detour)
    }

    /** Whether they can be on [target] before the day ends. */
    fun canReachToday(s: SimState, slot: Int, target: TileIndex, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        goOut()
        if (s.humans.tile[slot] == target) return true
        if (waterSpeed <= 0f) {
            // Even on roads nobody gets further than this in a day
            val most = (BehaviourRates.TILES_A_DAY * landSpeed / BehaviourRates.ROAD_COST + ROUNDING).toInt()
            if (distance(side, s.humans.tile[slot], target) > most) return false
            longest = minOf(detour, most)
        }
        findRoute(s, s.humans.tile[slot], target, 0, orNearer = false)
        if (!complete || route[steps - 1] != target) return false
        var days = 0f
        for (i in 0 until steps) days += cost(s, route[i])
        return days <= 1 + ROUNDING
    }

    /** Whether they get to their [home] in the end, going as far as each search brings them. */
    fun getsHome(s: SimState, slot: Int, home: TileIndex, ctx: SimContext): Boolean {
        prepare(s, slot, ctx)
        goHome()
        var here = s.humans.tile[slot]
        repeat(BehaviourRates.DETOURS) {
            if (isAt(s, here, home, 0)) return true
            findRoute(s, here, home, 0, orNearer = true)
            if (complete) return true
            if (steps == 0) return false
            here = route[steps - 1]
        }
        return false
    }

    /**
     * Whether a whole band on foot gets from [from] to a new home at [target], day by day on the very way that each of them will take.
     * On the way they have to spend no more time on end without water near them than [mostDry] tiles of plain ground take. People drink
     * where they spend the night, so water counts only where the way stays near it for a day.
     */
    fun leadsOnFoot(s: SimState, from: TileIndex, target: TileIndex, ctx: SimContext, mostDry: Int): Boolean {
        walker = -1
        foundFrom = -1
        isLandKnown = true
        isWaterKnown = true
        landSpeed = 1f
        waterSpeed = 0f
        detour = BehaviourRates.DETOUR
        goHome()
        var here = from
        var dry = 0f
        var wet = 0f
        repeat(BehaviourRates.LONGEST_MOVE) {
            if (isAt(s, here, target, 0)) return true
            findRoute(s, here, target, 0, orNearer = false)
            if (steps == 0) return false
            for (i in 0 until daySteps(s)) {
                here = route[i]
                val time = cost(s, here) * BehaviourRates.TILES_A_DAY
                if (ctx.resources.distance(ResourceTag.FRESH_WATER, here) > BehaviourRates.WATER_RANGE) {
                    dry += wet + time
                    wet = 0f
                    if (dry > mostDry + ROUNDING) return false
                } else if (dry > 0f) {
                    wet += time
                    if (wet >= BehaviourRates.TILES_A_DAY) dry = 0f
                    if (dry == 0f) wet = 0f
                }
            }
        }
        return false
    }

    /** The steps on the way home after which there is fresh water within 5 tiles, or a large number if there is none as far as they see. */
    fun stepsToWaterOnWay(s: SimState, slot: Int, home: TileIndex, day: Day, ctx: SimContext): Int {
        prepare(s, slot, ctx)
        goHome()
        findRoute(s, s.humans.tile[slot], home, 0, orNearer = true)
        for (i in 0 until steps) if (hasWaterAt(day, route[i], ctx)) return i + 1
        return Int.MAX_VALUE
    }

    /** One day towards [target], or towards their home. */
    fun go(s: SimState, slot: Int, target: TileIndex, ctx: SimContext, within: Int = 0, isHome: Boolean = false): Outcome {
        prepare(s, slot, ctx)
        if (isHome) goHome() else goOut()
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
        foundFrom = -1
        var here = s.humans.tile[slot]
        var days = 0f
        while (steps < route.size && days < 1f) {
            var best = -1
            var furthest = nearness(here, danger)
            forTilesNear(side, here, 1) { next ->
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
        foundFrom = -1
        seek(s, s.humans.tile[slot], -1, 0)
        if (steps > 0) follow(s, slot)
        escaping = false
    }

    private fun goOut() {
        longest = detour
        isHomeward = false
    }

    private fun goHome() {
        longest = BehaviourRates.DETOUR_WITH_MAP
        isHomeward = true
    }

    fun canSail(s: SimState, slot: Int, ctx: SimContext): Boolean = prepare(s, slot, ctx).let { waterSpeed > 0f }

    private fun prepare(s: SimState, slot: Int, ctx: SimContext) {
        if (walker == slot) return
        walker = slot
        foundFrom = -1
        val facts = factsOf(s.tree)
        val at = slot * KNOWN_WORDS
        val known = s.humans.known
        askedState = s
        askedContext = ctx
        landSpeed = 1f
        isLandKnown = !anyKnown(known, at, facts.modeNodes, Mode.MOVE_FAST.ordinal * KNOWN_WORDS)
        waterSpeed = 0f
        isWaterKnown = !anyKnown(known, at, facts.modeNodes, Mode.CROSS_WATER.ordinal * KNOWN_WORDS)
        detour = if (hasMap(s, slot)) BehaviourRates.DETOUR_WITH_MAP else BehaviourRates.DETOUR
    }

    // ---- The ground

    private fun isBridge(s: SimState, t: TileIndex): Boolean = s.world.siteType[t] == BRIDGE

    private fun isOpen(s: SimState, t: TileIndex): Boolean {
        if (open[t]) return true
        if (!escaping && waterSpeed <= 0f) return false
        val world = s.world
        if (!escaping && (world.fireDays[t] != NOTHING || world.floodDays[t] != NOTHING)) return false
        if (world.water[t] == NOTHING || isBridge(s, t)) return true
        return waterSpeed > 0f && (waterRange >= side || shore.distance(s, t) <= waterRange)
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

    private fun costOnFoot(s: SimState, t: TileIndex): Float {
        val site = s.world.siteType[t]
        val hard = s.world.materials[s.world.material[t].toInt() and 0xFF].hardness >= BehaviourRates.HARD_GROUND
        val tiles = if (hard && site != BRIDGE) BehaviourRates.HARD_GROUND_COST else 1f
        return (if (site == ROAD) tiles * BehaviourRates.ROAD_COST else tiles) / BehaviourRates.TILES_A_DAY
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

    // ---- The way

    /** Fills [route] with the way to [target], or if they want one that only leads [orNearer] with the way to the nearest tile to it. */
    private fun findRoute(s: SimState, from: TileIndex, target: TileIndex, within: Int, orNearer: Boolean) {
        if (from == foundFrom && target == foundTarget && within == foundWithin && longest == foundLongest &&
            isHomeward == foundHomeward
        ) {
            return
        }
        foundFrom = -1
        steps = 0
        if (goStraight(s, from, target, within)) {
            keep(from, target, within)
            return
        }
        // Whoever has only to come near something may do so from their own side of the water
        if (within == 0 && waterSpeed <= 0f && !joined.mayJoin(from, target)) {
            steps = 0
            complete = false
            return
        }
        if (waterSpeed <= 0f && distance(side, from, target) <= longest + within) {
            val map = if (longest <= BehaviourRates.DETOUR) ways else longWays
            steps = map.find(from, target, within, longest, route)
            complete = steps > 0
            if (complete) keep(from, target, within)
            if (complete || !orNearer) return
        }
        if (isHomeward) findWayHome(s, from, target, within) else seek(s, from, target, within)
    }

    /** With a boat if the search of the day finds such a way, else on foot, however long that is. */
    private fun findWayHome(s: SimState, from: TileIndex, target: TileIndex, within: Int) {
        val trySailing = waterSpeed > 0f && distance(side, from, target) <= detour + within
        if (trySailing) {
            seek(s, from, target, within)
            if (complete) return
        }
        val walked = waysHome.find(from, target, route)
        if (walked > 0) {
            steps = walked
            complete = true
            keep(from, target, within)
        } else if (!trySailing) {
            seek(s, from, target, within)
        }
    }

    private fun keep(from: TileIndex, target: TileIndex, within: Int) {
        foundFrom = from
        foundTarget = target
        foundWithin = within
        foundLongest = longest
        foundHomeward = isHomeward
    }

    /**
     * Follows the straight way for as far as anyone looks, and the way home to its end: ground that is clear for a while may still
     * end before an obstacle. [route] keeps as many steps as it holds. False if something is in the way.
     */
    private fun goStraight(s: SimState, from: TileIndex, target: TileIndex, within: Int): Boolean {
        val side = side
        val goalX = target % side
        val goalY = target / side
        val near = if (within == 0 && !open[target]) 1 else within
        val masks = map.masks
        var x = from % side
        var y = from / side
        var here = from
        val most = if (isHomeward) Int.MAX_VALUE else detour
        var length = 0
        while (length++ < most) {
            val dx = Integer.signum(goalX - x)
            val dy = Integer.signum(goalY - y)
            val next = here + dy * side + dx
            // Where people can walk, those with boats can too
            val d = StepMap.DIRECTION[(dy + 1) * 3 + dx + 1]
            val onFoot = if (d < 0) open[here] else masks[here].toInt() and (1 shl d) != 0
            if (!onFoot && ((!escaping && waterSpeed <= 0f) || !isWay(s, here, next))) return false
            x += dx
            y += dy
            here = next
            if (steps < route.size) route[steps++] = here
            if (maxOf(StrictMath.abs(goalX - x), StrictMath.abs(goalY - y)) <= near) {
                complete = true
                return true
            }
        }
        // Clear for as far as anyone looks
        complete = false
        return true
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
            forTilesNear(side, here, 1) { t ->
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

    /** Goes along [route] until the day is over. */
    private fun follow(s: SimState, slot: Int) {
        for (i in 0 until daySteps(s)) {
            val t = route[i]
            s.humans.tile[slot] = t
            if (s.world.water[t] != NOTHING && !isBridge(s, t)) crossedWater = true
        }
    }

    /** How many steps of [route] fit into a day, one at least. */
    private fun daySteps(s: SimState): Int {
        if (!isLandKnown) {
            // Whoever gets there on foot within the day needs no look at their carts
            var days = 0f
            for (i in 0 until steps) {
                days += if (s.world.water[route[i]] != NOTHING) 2f else costOnFoot(s, route[i])
                if (days > 1f) break
            }
            if (days <= 1f) return steps
        }
        var left = 1f
        for (i in 0 until steps) {
            left -= cost(s, route[i])
            if (i > 0 && left < -ROUNDING) return i
        }
        return steps
    }

    /** How near two tiles are: first by distance, then by how far off the straight line. */
    private fun nearness(a: TileIndex, b: TileIndex): Int {
        val dx = StrictMath.abs(a % side - b % side)
        val dy = StrictMath.abs(a / side - b / side)
        return maxOf(dx, dy) * 1024 + dx + dy
    }

    private companion object {
        const val NOTHING: Byte = 0
        const val ROUNDING = 1e-4f
        val BRIDGE = SiteType.BRIDGE.ordinal.toByte()
        val ROAD = SiteType.ROAD.ordinal.toByte()
    }
}
