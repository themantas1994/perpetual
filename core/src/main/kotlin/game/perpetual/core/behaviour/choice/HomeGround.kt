package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * What can be gathered from a home: every tile within 3 of the dry land and the bridges that somebody on foot reaches without going
 * further than 5 tiles from it (spec 4.3, 5.5).
 */
internal class HomeGround {
    /** By tile: the number of the last walk that stood on it, and of the last that could gather it. A new number makes all of it old. */
    private var walked = IntArray(0)
    private var gathered = IntArray(0)
    private var walk = 0

    /** The same for the walk that looks for a place to stand. */
    private var stoodOn = IntArray(0)
    private var stand = 0
    private val queue = IntArray((2 * BehaviourRates.HOME_RANGE + 1) * (2 * BehaviourRates.HOME_RANGE + 1))

    fun walkAround(s: SimState, home: TileIndex) {
        if (walked.size != s.world.tiles) {
            walked = IntArray(s.world.tiles)
            gathered = IntArray(s.world.tiles)
            walk = 0
        }
        val side = s.world.side
        walk++
        walked[home] = walk
        queue[0] = home
        var next = 0
        var met = 1
        while (next < met) {
            val here = queue[next++]
            forTilesNear(side, here, BehaviourRates.FORAGE_RANGE) { gathered[it] = walk }
            forTilesNear(side, here, 1) { t ->
                if (walked[t] != walk && distance(side, t, home) <= BehaviourRates.HOME_RANGE && isStepOnFoot(s, here, t)) {
                    walked[t] = walk
                    queue[met++] = t
                }
            }
        }
    }

    /**
     * Where to stand to gather [food] from [home]: the first dry tile within 3 of it on a walk outwards from home, -1 if there is none.
     * It does not depend on who asks. A place that was the nearest to each one's own would be another one on each day of a way round
     * water, and they would walk to and fro until they starve.
     */
    fun standFor(s: SimState, home: TileIndex, food: TileIndex): TileIndex {
        val side = s.world.side
        if (stoodOn.size != s.world.tiles) stoodOn = IntArray(s.world.tiles)
        stand++
        stoodOn[home] = stand
        queue[0] = home
        var next = 0
        var met = 1
        while (next < met) {
            val here = queue[next++]
            if (distance(side, here, food) <= BehaviourRates.FORAGE_RANGE && isSafe(s, here)) return here
            forTilesNear(side, here, 1) { t ->
                if (stoodOn[t] != stand && distance(side, t, home) <= BehaviourRates.HOME_RANGE && isStepOnFoot(s, here, t)) {
                    stoodOn[t] = stand
                    queue[met++] = t
                }
            }
        }
        return -1
    }

    private fun isSafe(s: SimState, t: TileIndex): Boolean = !isInWater(s, t) && s.world.fireDays[t] <= 0 && s.world.floodDays[t] <= 0

    /** Whether the last walk stood on [tile]. */
    fun wasWalked(tile: TileIndex): Boolean = walked[tile] == walk

    /** Whether [tile] can be gathered from the home that was walked around last. */
    fun canGather(tile: TileIndex): Boolean = gathered[tile] == walk

    companion object {
        /** No tile further from home than this can be gathered. */
        const val RANGE = BehaviourRates.HOME_RANGE + BehaviourRates.FORAGE_RANGE
    }
}
