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
    /** One tile of border round the square, which counts as met, so that nothing has to look whether it is still inside. */
    private val radius = longest + BehaviourRates.FORAGE_RANGE
    private val across = 2 * radius + 1
    private val stride = across + 2

    private class Place(tiles: Int) {
        var target = -1
        var within = 0
        var x = 0
        var y = 0

        /** By tile of a square around the target: 1 where they have arrived, one more for each step from there, 0 if not met yet. */
        val steps = ByteArray(tiles)

        /**
         * The tiles of that square in the order they were met, each as `tile shl 16 or place in the square`; [next] is the first whose
         * neighbours have not been looked at.
         */
        val queue = IntArray(tiles)
        var next = 0
        var met = 0
    }

    private val places = Array(kept) { Place(stride * stride) }
    private val near = IntArray(8) { (StepMap.DY[it]) * stride + StepMap.DX[it] }
    private var side = 0
    private var map = StepMap()

    /** [map] has the steps that can be taken today. */
    fun beginDay(side: Int, map: StepMap) {
        this.side = side
        this.map = map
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
        val steps = place.steps
        val masks = map.masks
        val shift = map.shift
        var here = from
        var i = at(place, from)
        // By how much the way may still bend: of ways of the same length the straighter one
        var x = from % side - place.x
        var y = from / side - place.y
        var count = 0
        while (left > 1) {
            left--
            var best = -1
            var least = Int.MAX_VALUE
            var bits = masks[here].toInt() and 0xFF
            while (bits != 0) {
                val d = Integer.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                if (steps[i + near[d]].toInt() != left) continue
                val spread = StrictMath.abs(x + StepMap.DX[d]) + StrictMath.abs(y + StepMap.DY[d])
                if (spread < least) {
                    least = spread
                    best = d
                }
            }
            here += shift[best]
            i += near[best]
            x += StepMap.DX[best]
            y += StepMap.DY[best]
            route[count++] = here
        }
        return count
    }

    private fun placeOf(target: TileIndex, within: Int): Place {
        val place = places[(target * SPREAD + within).ushr(1) % kept]
        if (place.target == target && place.within == within) return place
        place.target = target
        place.within = within
        place.x = target % side
        place.y = target / side
        place.next = 0
        place.met = 0
        val steps = place.steps
        steps.fill(0)
        for (i in 0 until stride) {
            steps[i] = EDGE
            steps[steps.size - 1 - i] = EDGE
            steps[i * stride] = EDGE
            steps[i * stride + stride - 1] = EDGE
        }
        val close = if (within == 0 && !map.open[target]) 1 else within
        forTilesNear(side, target, close) { t ->
            if (map.open[t]) {
                val i = at(place, t)
                steps[i] = 1
                place.queue[place.met++] = (t shl 16) or i
            }
        }
        return place
    }

    /** Goes on until [from] is met. Returns its number of steps and one, 0 if it is more than [most] steps away. */
    private fun search(place: Place, from: TileIndex, most: Int): Int {
        val goal = at(place, from)
        if (goal < 0) return 0
        // Somebody who stands where nobody should, in a flood or a fire, leaves by the best tile beside them
        if (!map.open[from]) return searchBeside(place, from, most)
        val steps = place.steps
        val queue = place.queue
        val masks = map.masks
        val shift = map.shift
        var next = place.next
        var met = place.met
        while (steps[goal].toInt() == 0) {
            if (next == met) break
            val packed = queue[next]
            val i = packed and 0xFFFF
            val far = steps[i] + 1
            if (far > most + 1) break
            next++
            val here = packed ushr 16
            var bits = masks[here].toInt() and 0xFF
            while (bits != 0) {
                val d = Integer.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                val j = i + near[d]
                if (steps[j].toInt() == 0) {
                    steps[j] = far.toByte()
                    queue[met++] = ((here + shift[d]) shl 16) or j
                }
            }
        }
        place.next = next
        place.met = met
        return steps[goal].toInt().let { if (it > most + 1) 0 else it }
    }

    private fun searchBeside(place: Place, from: TileIndex, most: Int): Int {
        var least = 0
        var bits = map.masks[from].toInt() and 0xFF
        while (bits != 0) {
            val d = Integer.numberOfTrailingZeros(bits)
            bits = bits and (bits - 1)
            val steps = search(place, from + map.shift[d], most - 1)
            if (steps > 0 && (least == 0 || steps < least)) least = steps
        }
        return if (least == 0) 0 else least + 1
    }

    /** Where [t] stands in the square of [place], -1 outside it. */
    private fun at(place: Place, t: TileIndex): Int {
        val x = t % side - place.x + radius
        val y = t / side - place.y + radius
        return if (x < 0 || y < 0 || x >= across || y >= across) -1 else (y + 1) * stride + x + 1
    }

    private companion object {
        /** Sends the tiles of one neighbourhood to different places. */
        const val SPREAD = -0x61c88647

        /** More steps than anyone looks for. */
        const val EDGE: Byte = 127
    }
}

/**
 * Where people on foot can step today: dry land and bridges without fire or flood. It is looked at once a day, and only round the
 * tiles that are not as they were.
 */
internal class StepMap {
    /** By tile: whether anyone could stand there. */
    var open = BooleanArray(0)
        private set

    /** By tile: a bit for each neighbour, in the order of [DX] and [DY], that a step leads to. */
    var masks = ByteArray(0)
        private set

    /** What each of those steps adds to the index of a tile. */
    val shift = IntArray(8)
    private var side = 0
    private var changed = IntArray(0)

    /** Takes over what [canStand] says of each tile. */
    inline fun beginDay(side: Int, canStand: (TileIndex) -> Boolean) {
        val isNew = resize(side)
        var count = 0
        val open = open
        val changed = changedTiles()
        for (t in open.indices) {
            val now = canStand(t)
            if (now != open[t]) {
                open[t] = now
                changed[count++] = t
            }
        }
        if (isNew || count > open.size / 16) lookAtAll() else lookNear(count)
    }

    fun changedTiles(): IntArray = changed

    fun resize(side: Int): Boolean {
        if (this.side == side) return false
        this.side = side
        open = BooleanArray(side * side)
        masks = ByteArray(side * side)
        changed = IntArray(side * side)
        for (d in 0 until 8) shift[d] = DY[d] * side + DX[d]
        return true
    }

    fun lookAtAll() {
        for (t in masks.indices) masks[t] = maskOf(t)
    }

    fun lookNear(count: Int) {
        for (i in 0 until count) forTilesNear(side, changed[i], 1) { masks[it] = maskOf(it) }
    }

    /** Nobody squeezes between two closed tiles that touch at a corner. */
    private fun maskOf(t: TileIndex): Byte {
        val x = t % side
        val y = t / side
        var mask = 0
        for (d in 0 until 8) {
            val nx = x + DX[d]
            val ny = y + DY[d]
            if (nx < 0 || ny < 0 || nx >= side || ny >= side || !open[ny * side + nx]) continue
            if (nx == x || ny == y || open[y * side + nx] || open[ny * side + x]) mask = mask or (1 shl d)
        }
        return mask.toByte()
    }

    companion object {
        /** The eight neighbours in the order of their index. */
        @JvmField val DX = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)

        @JvmField val DY = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

        /** The neighbour for `(dy + 1) * 3 + dx + 1`; nobody asks for the middle one. */
        @JvmField val DIRECTION = intArrayOf(0, 1, 2, 3, -1, 4, 5, 6, 7)
    }
}
