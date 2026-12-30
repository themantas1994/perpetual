package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * The fields within a range of a settlement's home, the most tended first, then the nearest, then the first. A list is made once a
 * day and kept in that order as fields are tended, harvested and laid out, whoever does it, so it is what a new look would find. The
 * number of a list is `g * Tally.RANGE_SLOTS + range slot`.
 */
internal class Fields(private val tally: Tally) {
    private val made = Kept(tally, Tally.RANGE_SLOTS)

    /** The `Tally.stamp` of what follows. */
    private var stamp = 0

    // By list
    private var offsets = IntArray(0)
    private var sizes = IntArray(0)
    private var ripening = IntArray(0)
    private var homes = IntArray(0)
    private var ranges = IntArray(0)
    private var built = IntArray(0)
    private var builtCount = 0

    /** A list takes `(2 x range + 1) squared` places from its offset. */
    private var tiles = IntArray(0)

    /** At the offset of a list and the place of a tile in its square, where the tile stands in the list. */
    private var places = IntArray(0)
    private var used = 0

    // For each tile the lists that hold it: a chain that begins at head[t] if headAt[t] is the stamp
    private var head = IntArray(0)
    private var headAt = IntArray(0)
    private var entryList = IntArray(0)
    private var entryNext = IntArray(0)
    private var entries = 0

    private var keys = LongArray(0)

    private fun renew(s: SimState) {
        if (stamp == tally.stamp) return
        stamp = tally.stamp
        used = 0
        entries = 0
        builtCount = 0
        if (head.size < s.world.tiles) {
            head = IntArray(s.world.tiles)
            headAt = IntArray(s.world.tiles)
        }
    }

    /** The list of the fields within [range] of the home of [g]. [inWindow] says which are in their harvest today. */
    inline fun of(s: SimState, g: Int, range: Int, inWindow: (TileIndex) -> Boolean): Int {
        val r = tally.rangeSlot(range)
        val list = g * Tally.RANGE_SLOTS + r
        if (made.get(g, r) != UNKNOWN) return list
        val home = s.settlements[g].home
        begin(s, list, home, range)
        var count = 0
        forTiles(s.world.side, home, range) { t ->
            if (isField(s, t)) {
                add(count++, key(s, home, t))
                if (inWindow(t)) ripening[list]++
            }
        }
        finish(s, list, count)
        made.put(g, r, list)
        return list
    }

    fun size(list: Int): Int = sizes[list]

    /** How many of the list are in their harvest today. */
    fun inWindow(list: Int): Int = ripening[list]

    fun at(list: Int, i: Int): TileIndex = tiles[offsets[list] + i]

    /** Where the first field stands that has been tended less than [full] times. */
    fun firstBelow(s: SimState, list: Int, full: Int): Int {
        var low = 0
        var high = sizes[list]
        while (low < high) {
            val middle = (low + high) ushr 1
            if (s.world.tended[at(list, middle)] >= full) low = middle + 1 else high = middle
        }
        return low
    }

    /** The field [t] was tended: it moves up in every list that holds it. */
    fun tended(s: SimState, t: TileIndex) {
        renew(s)
        var entry = if (headAt[t] == stamp) head[t] else -1
        while (entry >= 0) {
            rise(s, entryList[entry], t)
            entry = entryNext[entry]
        }
    }

    /** The field [t] was harvested: it moves down. */
    fun harvested(s: SimState, t: TileIndex) {
        renew(s)
        var entry = if (headAt[t] == stamp) head[t] else -1
        while (entry >= 0) {
            fall(s, entryList[entry], t)
            entry = entryNext[entry]
        }
    }

    /** The field [t] was laid out, outside its harvest: every list made today that reaches it takes it in. */
    fun added(s: SimState, t: TileIndex) {
        renew(s)
        for (i in 0 until builtCount) {
            val list = built[i]
            if (tilesBetween(s.world.side, homes[list], t) > ranges[list]) continue
            val end = sizes[list]++
            tiles[offsets[list] + end] = t
            places[offsets[list] + placeOf(s, list, t)] = end
            link(list, t)
            rise(s, list, t)
        }
    }

    private fun begin(s: SimState, list: Int, home: TileIndex, range: Int) {
        renew(s)
        if (list >= offsets.size) {
            val room = maxOf(list + 1, offsets.size * 2)
            offsets = offsets.copyOf(room)
            sizes = sizes.copyOf(room)
            ripening = ripening.copyOf(room)
            homes = homes.copyOf(room)
            ranges = ranges.copyOf(room)
            built = built.copyOf(room)
        }
        val square = (2 * range + 1) * (2 * range + 1)
        if (used + square > tiles.size) {
            val room = maxOf(used + square, tiles.size * 2)
            tiles = tiles.copyOf(room)
            places = places.copyOf(room)
        }
        if (keys.size < square) keys = LongArray(square)
        offsets[list] = used
        used += square
        homes[list] = home
        ranges[list] = range
        sizes[list] = 0
        ripening[list] = 0
    }

    private fun add(i: Int, key: Long) {
        keys[i] = key
    }

    private fun finish(s: SimState, list: Int, count: Int) {
        sortLongs(keys, count)
        val from = offsets[list]
        for (i in 0 until count) {
            val t = keys[i].toInt()
            tiles[from + i] = t
            places[from + placeOf(s, list, t)] = i
            link(list, t)
        }
        sizes[list] = count
        built[builtCount++] = list
    }

    private fun key(s: SimState, home: TileIndex, t: TileIndex): Long {
        val first = (Short.MAX_VALUE - s.world.tended[t]).toLong()
        return (first shl SCORE_BITS) or (tilesBetween(s.world.side, home, t).toLong() shl Int.SIZE_BITS) or t.toLong()
    }

    private fun isField(s: SimState, t: TileIndex): Boolean = isSite(s, t, game.perpetual.core.contracts.SiteType.FIELD)

    private fun link(list: Int, t: TileIndex) {
        if (entries == entryList.size) {
            val room = maxOf(FIRST_ROOM, entries * 2)
            entryList = entryList.copyOf(room)
            entryNext = entryNext.copyOf(room)
        }
        entryList[entries] = list
        entryNext[entries] = if (headAt[t] == stamp) head[t] else -1
        head[t] = entries++
        headAt[t] = stamp
    }

    private fun placeOf(s: SimState, list: Int, t: TileIndex): Int {
        val side = s.world.side
        val range = ranges[list]
        val x = t % side - homes[list] % side + range
        val y = t / side - homes[list] / side + range
        return y * (2 * range + 1) + x
    }

    /** As [key] orders them. Most differ in how much they were tended, which says it without a look at where they lie. */
    private fun comesBefore(s: SimState, list: Int, a: TileIndex, b: TileIndex): Boolean {
        val tendedA = s.world.tended[a]
        val tendedB = s.world.tended[b]
        return if (tendedA != tendedB) tendedA > tendedB else key(s, homes[list], a) < key(s, homes[list], b)
    }

    private fun rise(s: SimState, list: Int, t: TileIndex) {
        val from = offsets[list]
        var i = places[from + placeOf(s, list, t)]
        while (i > 0 && comesBefore(s, list, t, tiles[from + i - 1])) {
            move(s, list, tiles[from + i - 1], i)
            i--
        }
        move(s, list, t, i)
    }

    private fun fall(s: SimState, list: Int, t: TileIndex) {
        val from = offsets[list]
        var i = places[from + placeOf(s, list, t)]
        while (i < sizes[list] - 1 && comesBefore(s, list, tiles[from + i + 1], t)) {
            move(s, list, tiles[from + i + 1], i)
            i++
        }
        move(s, list, t, i)
    }

    private fun move(s: SimState, list: Int, t: TileIndex, to: Int) {
        tiles[offsets[list] + to] = t
        places[offsets[list] + placeOf(s, list, t)] = to
    }

    private companion object {
        const val SCORE_BITS = 40
        const val FIRST_ROOM = 1024
    }
}
