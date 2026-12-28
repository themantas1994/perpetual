package game.perpetual.core.contracts

/**
 * The arrays of a slot table ([Humans], [Animals]): slots 0 until count are alive, and removal moves the last one into the gap.
 * An array made here cannot be forgotten when a slot is cleared or moved.
 */
internal class SlotColumns(private val capacity: Int) {
    private val columns = ArrayList<Column>()

    fun ints(perSlot: Int = 1, empty: Int = 0): IntArray {
        val a = IntArray(capacity * perSlot) { empty }
        return add(a, perSlot) { from, to -> a.fill(empty, from, to) }
    }

    fun shorts(perSlot: Int = 1, empty: Short = 0): ShortArray {
        val a = ShortArray(capacity * perSlot) { empty }
        return add(a, perSlot) { from, to -> a.fill(empty, from, to) }
    }

    fun bytes(perSlot: Int = 1, empty: Byte = 0): ByteArray {
        val a = ByteArray(capacity * perSlot) { empty }
        return add(a, perSlot) { from, to -> a.fill(empty, from, to) }
    }

    fun longs(perSlot: Int = 1): LongArray {
        val a = LongArray(capacity * perSlot)
        return add(a, perSlot) { from, to -> a.fill(0L, from, to) }
    }

    fun floats(perSlot: Int = 1): FloatArray {
        val a = FloatArray(capacity * perSlot)
        return add(a, perSlot) { from, to -> a.fill(0f, from, to) }
    }

    fun booleans(): BooleanArray {
        val a = BooleanArray(capacity)
        return add(a, 1) { from, to -> a.fill(false, from, to) }
    }

    fun strings(): Array<String?> {
        val a = arrayOfNulls<String>(capacity)
        return add(a, 1) { from, to -> a.fill(null, from, to) }
    }

    fun clear(slot: Int) {
        for (c in columns) c.clear(slot * c.perSlot, (slot + 1) * c.perSlot)
    }

    fun copy(from: Int, to: Int) {
        for (c in columns) System.arraycopy(c.array, from * c.perSlot, c.array, to * c.perSlot, c.perSlot)
    }

    private fun <A : Any> add(array: A, perSlot: Int, clear: (Int, Int) -> Unit): A {
        columns += Column(array, perSlot, clear)
        return array
    }

    private class Column(val array: Any, val perSlot: Int, val clear: (from: Int, to: Int) -> Unit)
}

/** Slot by id, without boxing. Open addressing in a table at least twice as long as the ids it can hold, so it never fills. */
internal class IdIndex(capacity: Int) {
    private val length = Integer.highestOneBit(maxOf(capacity, 1) * 2 - 1) * 2
    private val mask = length - 1
    private val shift = Integer.numberOfLeadingZeros(mask)
    private val ids = IntArray(length) { FREE }
    private val slots = IntArray(length)

    /** The slot of [id], or -1. */
    fun find(id: Int): Int {
        val i = place(id)
        return if (ids[i] == FREE) -1 else slots[i]
    }

    fun put(id: Int, slot: Int) {
        val i = place(id)
        ids[i] = id
        slots[i] = slot
    }

    fun remove(id: Int) {
        var gap = place(id)
        if (ids[gap] == FREE) return
        var i = gap
        while (true) {
            i = (i + 1) and mask
            if (ids[i] == FREE) break
            // An entry may move back into the gap only if the gap is not before its first choice
            if (((i - home(ids[i])) and mask) >= ((i - gap) and mask)) {
                ids[gap] = ids[i]
                slots[gap] = slots[i]
                gap = i
            }
        }
        ids[gap] = FREE
    }

    private fun home(id: Int): Int = (id * SPREAD) ushr shift

    /** Where [id] stands, or the free place where it would go. */
    private fun place(id: Int): Int {
        require(id >= 0) { "id $id is negative" }
        var i = home(id)
        while (ids[i] != FREE && ids[i] != id) i = (i + 1) and mask
        return i
    }

    private companion object {
        const val FREE = -1
        const val SPREAD = -0x61c88647 // 2^32 divided by the golden ratio: neighbouring ids land far apart
    }
}
