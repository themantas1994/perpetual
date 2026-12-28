package game.perpetual.app.map

import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Snapshot
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The animals and people of the newest snapshot, and where each was the day before, so that they can walk from tile to tile. It
 * copies what it needs, because a snapshot must not be kept. Render thread only.
 */
internal class Crowd {
    private var side = 0
    private var tick = 0
    private var count = 0
    private var animals = 0

    // One entry for each, animals first
    private var key = IntArray(MOST)
    private var to = IntArray(MOST)
    private var from = IntArray(MOST)

    /** The species of an animal, the flags of a person. */
    private val look = ByteArray(MOST)

    // The ones before, swapped with those above
    private var oldKey = IntArray(MOST)
    private var oldTo = IntArray(MOST)
    private var oldFrom = IntArray(MOST)
    private val places = Places(MOST)

    private var blendStart = NO_BLEND

    /** When all have arrived. */
    @Volatile
    var blendEnds: Long = NO_BLEND
        private set

    /** Takes over a new snapshot at the time [now], in nanoseconds. */
    fun take(s: Snapshot, now: Long, speed: Speed) {
        val oldCount = count
        val sameDay = s.side == side && s.tick == tick
        val nextDay = s.side == side && s.tick - tick in 1..MOST_DAYS
        val dayLength = when (speed) {
            Speed.DAY -> SECOND
            Speed.WEEK -> SECOND / 7
            else -> 0
        }
        swap()
        copy(s)
        side = s.side
        tick = s.tick
        when {
            sameDay && now < blendEnds -> origins(oldCount) { i, old -> if (oldTo[old] == to[i]) oldFrom[old] else to[i] }

            nextDay && dayLength > 0 -> {
                origins(oldCount) { _, old -> oldTo[old] }
                blendStart = now
                blendEnds = now + dayLength
            }

            else -> {
                to.copyInto(from, endIndex = count)
                blendStart = NO_BLEND
                blendEnds = NO_BLEND
            }
        }
    }

    /** How much of the way they have walked, 0 to 1. */
    fun blend(now: Long): Float = if (now >= blendEnds) 1f else ((now - blendStart).toFloat() / (blendEnds - blendStart)).coerceIn(0f, 1f)

    /**
     * Writes [BYTES] bytes for each creature that is in view at some time on its way: from x, from y, to x, to y, then the column
     * and row of its picture, where on the tile it stands, and 0. Those written last are drawn on top. Returns how many.
     */
    fun pick(view: CameraView, dots: Boolean, out: ByteArray): Int {
        // A tile more on each side, because they do not all stand in the middle of their tile
        val left = floor(view.x - view.width / 2f / view.scale).toInt() - 1
        val right = ceil(view.x + view.width / 2f / view.scale).toInt()
        val top = floor(view.y - view.height / 2f / view.scale).toInt() - 1
        val bottom = ceil(view.y + view.height / 2f / view.scale).toInt()
        var n = 0

        fun add(i: Int, cell: Int) {
            val x0 = from[i] % side
            val y0 = from[i] / side
            val x1 = to[i] % side
            val y1 = to[i] / side
            if (maxOf(x0, x1) < left || minOf(x0, x1) > right || maxOf(y0, y1) < top || minOf(y0, y1) > bottom) return
            out[n] = x0.toByte()
            out[n + 1] = y0.toByte()
            out[n + 2] = x1.toByte()
            out[n + 3] = y1.toByte()
            out[n + 4] = (cell % AtlasLayout.COLUMNS).toByte()
            out[n + 5] = (cell / AtlasLayout.COLUMNS).toByte()
            out[n + 6] = scatter(key[i]).toByte()
            out[n + 7] = 0
            n += BYTES
        }

        for (i in 0 until animals) add(i, look[i].toInt().let { if (dots) AtlasLayout.animalDot(it) else AtlasLayout.animal(it) })
        for (followed in 0..FOLLOWED step FOLLOWED) {
            for (i in animals until count) {
                val flags = look[i].toInt()
                if (flags and FOLLOWED == followed) add(i, if (dots) AtlasLayout.personDot(flags) else AtlasLayout.person(flags))
            }
        }
        return n / BYTES
    }

    /** Writes two bytes for each tile: the number of people and the number of animals, up to 255. */
    fun density(out: ByteArray) {
        out.fill(0, 0, side * side * 2)
        for (i in 0 until count) {
            val at = to[i] * 2 + if (i < animals) 1 else 0
            if (out[at] != FULL) out[at]++
        }
    }

    private fun copy(s: Snapshot) {
        animals = 0
        count = 0
        val tiles = s.side * s.side
        for (i in 0 until s.animalCount.coerceIn(0, Limits.MAX_ANIMALS)) add(s.animalId[i] * 2, s.animalTile[i], s.animalSpecies[i], tiles)
        animals = count
        for (i in 0 until s.humanCount.coerceIn(0, Limits.MAX_HUMANS)) add(s.humanId[i] * 2 + 1, s.humanTile[i], s.humanFlags[i], tiles)
    }

    private fun add(key: Int, tile: Int, look: Byte, tiles: Int) {
        if (tile !in 0 until tiles) return
        this.key[count] = key
        this.to[count] = tile
        this.look[count] = look
        count++
    }

    /** Sets [from] with [origin] for everyone who was there before; the others start where they are. */
    private inline fun origins(oldCount: Int, origin: (i: Int, old: Int) -> Int) {
        places.fill(oldKey, oldCount)
        for (i in 0 until count) {
            val old = places.find(key[i])
            from[i] = if (old < 0) to[i] else origin(i, old)
        }
    }

    private fun swap() {
        key = oldKey.also { oldKey = key }
        to = oldTo.also { oldTo = to }
        from = oldFrom.also { oldFrom = from }
    }

    /** Where in its tile someone stands: 4 bits for x and 4 for y. */
    private fun scatter(key: Int): Int = (key * GOLDEN) ushr 24

    /** Position by key, without making objects. */
    private class Places(most: Int) {
        private val length = Integer.highestOneBit(most * 2 - 1) * 2
        private val shift = Integer.numberOfLeadingZeros(length - 1)
        private val places = IntArray(length)
        private var keys = IntArray(0)

        fun fill(keys: IntArray, count: Int) {
            this.keys = keys
            places.fill(-1)
            for (i in 0 until count) places[slot(keys[i])] = i
        }

        fun find(key: Int): Int = places[slot(key)]

        private fun slot(key: Int): Int {
            var i = (key * GOLDEN) ushr shift
            while (places[i] >= 0 && keys[places[i]] != key) i = (i + 1) and (length - 1)
            return i
        }
    }

    companion object {
        const val MOST = Limits.MAX_ANIMALS + Limits.MAX_HUMANS
        const val BYTES = 8

        /** After a longer jump in time nobody walks: it may be another world. */
        private const val MOST_DAYS = 2
        private const val FOLLOWED = 8
        private const val SECOND = 1_000_000_000L
        private const val NO_BLEND = Long.MIN_VALUE / 2
        private const val FULL: Byte = -1
        private const val GOLDEN = -0x61c88647 // 2^32 divided by the golden ratio: neighbouring numbers land far apart
    }
}
