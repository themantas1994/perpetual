package game.perpetual.core.behaviour

import game.perpetual.core.contracts.TileIndex

/**
 * The ways on foot to the places that people head for. A search goes from the place outwards until it meets whoever asked, and goes on
 * from there for the next who asks, so a crowd with one destination costs little more than one person. The distances do not depend on
 * who asked first. Places are kept until the day ends or another takes their room, of which there is for [kept].
 *
 * [longest] is the most steps that anyone asks for.
 */
internal class WaysTo(longest: Int, private val kept: Int) {
    private val radius = longest + BehaviourRates.FORAGE_RANGE
    private val across = 2 * radius + 1

    private class Place(tiles: Int) {
        var target = -1
        var within = 0

        /** By tile of a square around the target: 1 where they have arrived, one more for each step from there, 0 if not met yet. */
        val steps = ByteArray(tiles)

        /** The tiles of that square in the order they were met; [next] is the first whose neighbours have not been looked at. */
        val queue = ShortArray(tiles)
        var next = 0
        var met = 0
    }

    private val places = Array(kept) { Place(across * across) }
    private var side = 0
    private var open = BooleanArray(0)

    /** [open] has the tiles on which people can stand today. */
    fun beginDay(side: Int, open: BooleanArray) {
        this.side = side
        this.open = open
        for (place in places) place.target = -1
    }

    /**
     * Fills [route] with the shortest way from [from] to within [within] tiles of [target], or next to it if nobody can stand there.
     * Returns its steps, 0 if there is none of at most [most].
     */
    fun find(from: TileIndex, target: TileIndex, within: Int, most: Int, route: IntArray): Int {
        val place = placeOf(target, within)
        var left = search(place, from, most)
        if (left == 0) return 0
        var here = from
        var count = 0
        while (left > 1) {
            left--
            var best = -1
            var least = Int.MAX_VALUE
            forTilesNear(side, here, 1) { t ->
                // Of ways of the same length the straighter one
                if (stepsAt(place, t) == left && spread(t, target) < least && isStep(here, t)) {
                    least = spread(t, target)
                    best = t
                }
            }
            route[count++] = best
            here = best
        }
        return count
    }

    private fun placeOf(target: TileIndex, within: Int): Place {
        val place = places[(target * SPREAD + within).ushr(1) % kept]
        if (place.target == target && place.within == within) return place
        place.target = target
        place.within = within
        place.steps.fill(0)
        place.next = 0
        place.met = 0
        val near = if (within == 0 && !open[target]) 1 else within
        forTilesNear(side, target, near) { t -> if (open[t]) meet(place, at(place, t), 1) }
        return place
    }

    private fun meet(place: Place, i: Int, steps: Int) {
        place.steps[i] = steps.toByte()
        place.queue[place.met++] = i.toShort()
    }

    /** Goes on until [from] is met. Returns its number of steps and one, 0 if it is more than [most] steps away. */
    private fun search(place: Place, from: TileIndex, most: Int): Int {
        val goal = at(place, from)
        if (goal < 0) return 0
        // Somebody who stands where nobody should, in a flood or a fire, leaves by the best tile beside them
        if (!open[from]) return searchBeside(place, from, most)
        val steps = place.steps
        while (steps[goal].toInt() == 0) {
            if (place.next == place.met) return 0
            val i = place.queue[place.next].toInt()
            val far = steps[i] + 1
            if (far > most + 1) return 0
            place.next++
            lookAround(place, i, far)
        }
        return steps[goal].toInt().let { if (it > most + 1) 0 else it }
    }

    private fun searchBeside(place: Place, from: TileIndex, most: Int): Int {
        var least = 0
        forTilesNear(side, from, 1) { t ->
            if (open[t] && isStep(from, t)) {
                val steps = search(place, t, most - 1)
                if (steps > 0 && (least == 0 || steps < least)) least = steps
            }
        }
        return if (least == 0) 0 else least + 1
    }

    private fun lookAround(place: Place, i: Int, far: Int) {
        val x = i % across - radius + place.target % side
        val y = i / across - radius + place.target / side
        val here = y * side + x
        forTilesNear(side, here, 1) { t ->
            val j = at(place, t)
            if (j >= 0 && place.steps[j].toInt() == 0 && isStep(here, t)) meet(place, j, far)
        }
    }

    private fun stepsAt(place: Place, t: TileIndex): Int = at(place, t).let { if (it < 0) 0 else place.steps[it].toInt() }

    /** Where [t] stands in the square of [place], -1 outside it. */
    private fun at(place: Place, t: TileIndex): Int {
        val x = t % side - place.target % side + radius
        val y = t / side - place.target / side + radius
        return if (x < 0 || y < 0 || x >= across || y >= across) -1 else y * across + x
    }

    private fun isStep(from: TileIndex, to: TileIndex): Boolean {
        if (!open[to]) return false
        val along = from / side * side + to % side
        val down = to / side * side + from % side
        return along == from || down == from || open[along] || open[down]
    }

    private fun spread(a: TileIndex, b: TileIndex): Int = StrictMath.abs(a % side - b % side) + StrictMath.abs(a / side - b / side)

    private companion object {
        /** Sends the tiles of one neighbourhood to different places. */
        const val SPREAD = -0x61c88647
    }
}
