package game.perpetual.core.behaviour

import game.perpetual.core.contracts.TileIndex

/**
 * The ways on foot to homes that are further off than [WaysTo] looks, however long they are. As there, a search goes from the home
 * outwards, and only as far as somebody asks, so a band on the move costs one search. Each day of walking leads to a tile with fewer
 * steps left, so nobody turns back before an obstacle. Of ways of the same length it takes the straighter one, as [WaysTo] does.
 * The homes are kept until the day ends or another takes their room.
 */
internal class WaysHome {
    private class Place {
        var home = -1

        /** By tile of the world: 1 at home, one more for each step from there, 0 if not met yet. */
        var steps = IntArray(0)

        /** The tiles in the order they were met; [next] is the first whose neighbours have not been looked at. */
        var queue = IntArray(0)
        var next = 0
        var met = 0
    }

    private val places = Array(KEPT) { Place() }
    private var turn = 0
    private var side = 0
    private var map = StepMap()

    /** [map] has the steps that can be taken today. */
    fun beginDay(side: Int, map: StepMap) {
        this.side = side
        this.map = map
        for (place in places) place.home = -1
    }

    /** Fills [route] with the first steps of a shortest way from [from] to [home], as many as it holds. Their number, 0 for no way. */
    fun find(from: TileIndex, home: TileIndex, route: IntArray): Int {
        if (!map.open[from]) return 0
        val place = placeOf(home)
        search(place, from)
        var left = place.steps[from]
        var here = from
        // By how much the way may still bend
        var x = from % side - home % side
        var y = from / side - home / side
        var count = 0
        while (left > 1 && count < route.size) {
            left--
            var best = -1
            var least = Int.MAX_VALUE
            var bits = map.masks[here].toInt() and 0xFF
            while (bits != 0) {
                val d = Integer.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                if (place.steps[here + map.shift[d]] != left) continue
                val spread = StrictMath.abs(x + StepMap.DX[d]) + StrictMath.abs(y + StepMap.DY[d])
                if (spread < least) {
                    least = spread
                    best = d
                }
            }
            here += map.shift[best]
            x += StepMap.DX[best]
            y += StepMap.DY[best]
            route[count++] = here
        }
        return count
    }

    private fun placeOf(home: TileIndex): Place {
        for (place in places) if (place.home == home) return place
        val place = places[turn++ % KEPT]
        if (place.steps.size != map.open.size) {
            place.steps = IntArray(map.open.size)
            place.queue = IntArray(map.open.size)
        } else {
            place.steps.fill(0)
        }
        place.home = home
        place.next = 0
        place.met = 0
        // Whoever gets beside a home that burns or is under water has arrived
        forTilesNear(side, home, if (map.open[home]) 0 else 1) { if (map.open[it]) meet(place, it, 1) }
        return place
    }

    private fun meet(place: Place, tile: TileIndex, steps: Int) {
        place.steps[tile] = steps
        place.queue[place.met++] = tile
    }

    private fun search(place: Place, from: TileIndex) {
        val steps = place.steps
        while (steps[from] == 0 && place.next < place.met) {
            val here = place.queue[place.next++]
            var bits = map.masks[here].toInt() and 0xFF
            while (bits != 0) {
                val to = here + map.shift[Integer.numberOfTrailingZeros(bits)]
                bits = bits and (bits - 1)
                if (steps[to] == 0) meet(place, to, steps[here] + 1)
            }
        }
    }

    private companion object {
        const val KEPT = 8
    }
}
