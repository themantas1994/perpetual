package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.SimState

/** Stands for an answer that is not kept. Kept answers are tiles, ids and counts, so -1 says "there is none". */
internal const val UNKNOWN = Int.MIN_VALUE

/** Something kept by settlement that can be told to look again. */
internal interface Forgettable {
    fun forget(g: Int)
}

/**
 * A number for each of [width] questions about each settlement (or tile) g, good until the day ends or it is [forget]ten. The
 * arrays grow to the most that was asked and are then reused.
 */
internal class Kept(private val tally: Tally, private val width: Int) : Forgettable {
    /**
     * For each question the `Tally.stamp` under which its value was found, which is never 0, and then the value: side by side, so
     * that reading an answer touches one place in memory.
     */
    private var cells = IntArray(0)

    fun get(g: Int, k: Int = 0): Int {
        val i = 2 * (g * width + k)
        return if (i < cells.size && cells[i] == tally.stamp) cells[i + 1] else UNKNOWN
    }

    fun put(g: Int, k: Int, value: Int) {
        val i = 2 * (g * width + k)
        if (i >= cells.size) cells = cells.copyOf(maxOf(2 * (g + 1) * width, cells.size * 2))
        cells[i] = tally.stamp
        cells[i + 1] = value
    }

    override fun forget(g: Int) {
        for (i in 2 * g * width until minOf(cells.size, 2 * (g + 1) * width) step 2) cells[i] = 0
    }

    fun forget(g: Int, k: Int) {
        val i = 2 * (g * width + k)
        if (i < cells.size) cells[i] = 0
    }

    fun forgetAll() = cells.fill(0)

    /**
     * The kept tile (or id) if it still [holds] or was none, else what [look] finds now. What is taken from the land can only make
     * tiles stop holding, so this is what a new look would find.
     */
    inline fun find(g: Int, k: Int, holds: (Int) -> Boolean, look: () -> Int): Int {
        val before = get(g, k)
        if (before != UNKNOWN && (before < 0 || holds(before))) return before
        val found = look()
        put(g, k, found)
        return found
    }
}

/** A count for each settlement of what was done today. */
internal class DayCount(private val tally: Tally) {
    private var values = IntArray(0)
    private var days = IntArray(0)
    private var ids = IntArray(0)

    fun get(s: SimState, g: Int): Int = if (g < days.size && days[g] == tally.day && ids[g] == s.settlements[g].id) values[g] else 0

    fun set(s: SimState, g: Int, value: Int) {
        if (g >= days.size) {
            val room = maxOf(g + 1, s.settlements.size * 2)
            values = values.copyOf(room)
            days = days.copyOf(room)
            ids = ids.copyOf(room)
        }
        values[g] = value
        days[g] = tally.day
        ids[g] = s.settlements[g].id
    }
}

/**
 * A list of members for each settlement, made once a day in the order of a key and then gone through from the front. The list of the
 * settlement at g lies where its members lie in [Tally], so it has room for all of them.
 */
internal class TownList(private val tally: Tally) : Forgettable {
    private var items = IntArray(0)

    /** The slot that each of [items] had when the list was made. */
    private var slots = IntArray(0)
    private var keys = LongArray(0)
    private var sizes = IntArray(0)
    private var fronts = IntArray(0)
    private var at = IntArray(0)

    fun isBuilt(g: Int): Boolean = g < at.size && at[g] == tally.stamp

    override fun forget(g: Int) {
        if (g < at.size) at[g] = 0
    }

    /**
     * Makes the list of [g] anew unless it stands: the members for which [key] is not [LEAVE_OUT], the lowest keys first. The low
     * 32 bits of a key are what [item] gives back.
     */
    inline fun build(s: SimState, g: Int, key: (Int) -> Long) {
        if (isBuilt(g)) return
        val from = tally.startOf(s, g)
        val members = tally.members(s, g)
        val room = scratch(members)
        var count = 0
        for (i in from until from + members) {
            val k = key(tally.slotAt(i))
            if (k != LEAVE_OUT) room[count++] = k
        }
        keep(s, g, from, count)
    }

    fun scratch(members: Int): LongArray {
        if (keys.size < members) keys = LongArray(maxOf(members, keys.size * 2))
        return keys
    }

    fun keep(s: SimState, g: Int, from: Int, count: Int) {
        if (items.size < s.humans.count) {
            items = items.copyOf(s.humans.count * 2)
            slots = slots.copyOf(s.humans.count * 2)
        }
        if (g >= at.size) {
            val room = s.settlements.size * 2
            sizes = sizes.copyOf(room)
            fronts = fronts.copyOf(room)
            at = at.copyOf(room)
        }
        sortLongs(keys, count)
        for (i in 0 until count) {
            items[from + i] = keys[i].toInt()
            slots[from + i] = s.humans.slotOf(items[from + i])
        }
        sizes[g] = count
        fronts[g] = 0
        at[g] = tally.stamp
    }

    fun size(g: Int): Int = sizes[g]

    /** How many at the front are done with. */
    fun front(g: Int): Int = fronts[g]

    fun passOver(g: Int, front: Int) {
        fronts[g] = front
    }

    /** The id of the [i]th of the list. */
    fun item(s: SimState, g: Int, i: Int): Int = items[tally.startOf(s, g) + i]

    /** The slot of the [i]th of the list, -1 if they are gone. */
    fun slot(s: SimState, g: Int, i: Int): Int {
        val at = tally.startOf(s, g) + i
        val id = items[at]
        val was = slots[at]
        return if (was >= 0 && was < s.humans.count && s.humans.id[was] == id) was else s.humans.slotOf(id)
    }

    /** Puts at [i] what stands at [from]. */
    fun take(s: SimState, g: Int, i: Int, from: Int) {
        val first = tally.startOf(s, g)
        items[first + i] = items[first + from]
        slots[first + i] = slots[first + from]
    }

    fun set(s: SimState, g: Int, i: Int, id: Int, slot: Int) {
        val at = tally.startOf(s, g) + i
        items[at] = id
        slots[at] = slot
    }

    fun shrink(g: Int) {
        sizes[g]--
    }

    companion object {
        const val LEAVE_OUT = Long.MIN_VALUE
    }
}

/** A key that puts [first] in order and then [second], which is not negative. */
internal fun keyOf(first: Int, second: Int): Long = (first.toLong() shl Int.SIZE_BITS) or second.toLong()

/** Sorts the first [count] values in place. The library's sort may make room of its own on a phone, which a tick must not. */
internal fun sortLongs(values: LongArray, count: Int) {
    for (root in count / 2 - 1 downTo 0) sink(values, root, count)
    for (end in count - 1 downTo 1) {
        val top = values[0]
        values[0] = values[end]
        values[end] = top
        sink(values, 0, end)
    }
}

private fun sink(values: LongArray, from: Int, count: Int) {
    var at = from
    val value = values[at]
    while (2 * at + 1 < count) {
        var child = 2 * at + 1
        if (child + 1 < count && values[child + 1] > values[child]) child++
        if (values[child] <= value) break
        values[at] = values[child]
        at = child
    }
    values[at] = value
}
