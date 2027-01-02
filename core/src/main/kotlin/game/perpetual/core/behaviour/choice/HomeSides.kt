package game.perpetual.core.behaviour

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * For each settlement, the tiles within 5 of its home that are on its side of the water: joined to it by a way on foot that never goes
 * further than 5 tiles from it (spec 4.5). A walk is kept from day to day, and made anew when water or a bridge has come or gone, or
 * the group has another home.
 */
internal class HomeSides {
    /** By group: the home that was walked around, -1 for none. */
    private var walkedFrom = IntArray(0)

    /** By group, one square around its home: whether that tile is on its side. */
    private var isOn = BooleanArray(0)

    /** By tile: whether it was dry on the day that began last, a bridge included. */
    private var isDry = BooleanArray(0)
    private val queue = IntArray(AREA)

    fun beginDay(s: SimState, groups: Int) {
        if (walkedFrom.size < groups) {
            walkedFrom = IntArray(groups * 2) { -1 }
            isOn = BooleanArray(groups * 2 * AREA)
        }
        var isSame = isDry.size == s.world.tiles
        if (!isSame) isDry = BooleanArray(s.world.tiles)
        for (t in 0 until s.world.tiles) {
            val dry = !isInWater(s, t)
            if (isDry[t] != dry) {
                isDry[t] = dry
                isSame = false
            }
        }
        if (!isSame) walkedFrom.fill(-1)
    }

    fun isOnSide(s: SimState, group: Int, home: TileIndex, tile: TileIndex): Boolean {
        if (distance(s.world.side, tile, home) > BehaviourRates.HOME_RANGE) return false
        if (walkedFrom[group] != home) walk(s, group, home)
        return isOn[group * AREA + placeOf(s.world.side, home, tile)]
    }

    /** Where [t] stands in the square around [home]. */
    private fun placeOf(side: Int, home: TileIndex, t: TileIndex): Int =
        (t / side - home / side + BehaviourRates.HOME_RANGE) * ACROSS + t % side - home % side + BehaviourRates.HOME_RANGE

    private fun walk(s: SimState, group: Int, home: TileIndex) {
        val side = s.world.side
        val first = group * AREA
        walkedFrom[group] = home
        isOn.fill(false, first, first + AREA)
        isOn[first + placeOf(side, home, home)] = true
        queue[0] = home
        var next = 0
        var met = 1
        while (next < met) {
            val here = queue[next++]
            forTilesNear(side, here, 1) { t ->
                if (distance(side, t, home) <= BehaviourRates.HOME_RANGE && !isOn[first + placeOf(side, home, t)] &&
                    isStepOnFoot(s, here, t)
                ) {
                    isOn[first + placeOf(side, home, t)] = true
                    queue[met++] = t
                }
            }
        }
    }

    private companion object {
        const val ACROSS = 2 * BehaviourRates.HOME_RANGE + 1
        const val AREA = ACROSS * ACROSS
    }
}
