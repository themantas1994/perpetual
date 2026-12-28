package game.perpetual.core.save

import java.util.zip.Inflater

/** A name or a line of text is never near this long. It bounds what a wrong length can ask for. */
internal const val MAX_TEXT = 1 shl 20

/** For lists that have no limit of their own but that are read into an array of the length the file gives. */
internal const val MAX_LIST = 10_000

/** Why a file cannot be loaded. */
internal class Unreadable(val reason: SaveError) : Exception(reason.name)

internal fun damaged(): Nothing = throw Unreadable(SaveError.DAMAGED)

/**
 * Collects what goes into one part of a file. All numbers are big-endian. Each text is written out once in a part and named by its
 * number from then on: a world's names and tags come back in thousands of memories.
 */
internal class ByteSink {
    var bytes = ByteArray(1 shl 16)
        private set
    var size = 0
        private set

    /** The texts written so far, with their numbers. */
    private val texts = mutableMapOf<String, Int>()

    fun clear() {
        size = 0
        texts.clear()
    }

    /** Makes room for [n] more bytes and returns where they start. */
    private fun room(n: Int): Int {
        val at = size
        size += n
        if (size > bytes.size) bytes = bytes.copyOf(maxOf(size, bytes.size * 2))
        return at
    }

    private fun put(at: Int, value: Long, width: Int) {
        for (i in 0 until width) bytes[at + i] = (value ushr (8 * (width - 1 - i))).toByte()
    }

    fun byte(v: Int) {
        val at = room(1)
        bytes[at] = v.toByte()
    }

    fun bool(v: Boolean) = byte(if (v) 1 else 0)

    fun short(v: Int) {
        val at = room(2)
        put(at, v.toLong(), 2)
    }

    fun int(v: Int) {
        val at = room(4)
        put(at, v.toLong(), 4)
    }

    fun long(v: Long) {
        val at = room(8)
        put(at, v, 8)
    }

    /** Bit for bit, so that every value comes back as it was. */
    fun float(v: Float) = int(v.toRawBits())

    /** How many of something follow. A save with more than [max] could not be read, so it is not written. */
    fun count(n: Int, max: Int = Int.MAX_VALUE) {
        require(n <= max) { "$n of something that a save holds $max of" }
        int(n)
    }

    /** -1 for none, otherwise the number of the text. A number not used before is followed by the text itself. */
    fun text(v: String?) {
        if (v == null) {
            int(-1)
            return
        }
        val known = texts[v]
        if (known != null) {
            int(known)
            return
        }
        int(texts.size)
        texts[v] = texts.size
        val encoded = v.encodeToByteArray()
        require(encoded.size <= MAX_TEXT) { "a text of ${encoded.size} bytes" }
        int(encoded.size)
        bytes(encoded)
    }

    fun bytes(a: ByteArray, count: Int = a.size) {
        val at = room(count)
        a.copyInto(bytes, at, 0, count)
    }

    fun shorts(a: ShortArray, count: Int = a.size) {
        for (i in 0 until count) short(a[i].toInt())
    }

    fun ints(a: IntArray, count: Int = a.size) {
        for (i in 0 until count) int(a[i])
    }

    fun longs(a: LongArray, count: Int = a.size) {
        for (i in 0 until count) long(a[i])
    }

    fun floats(a: FloatArray, count: Int = a.size) {
        for (i in 0 until count) float(a[i])
    }

    /** The first [count] of an array of one of the plain types. */
    fun column(a: Any, count: Int) {
        when (a) {
            is ByteArray -> bytes(a, count)
            is ShortArray -> shorts(a, count)
            is IntArray -> ints(a, count)
            is LongArray -> longs(a, count)
            is FloatArray -> floats(a, count)
            is BooleanArray -> for (i in 0 until count) bool(a[i])
            else -> error("no way to write ${a.javaClass}")
        }
    }
}

/**
 * Takes one chunk apart. It inflates as it goes, so neither the length that the file claims nor what the bytes would inflate to is
 * ever held as a whole. Everything that does not fit ends in [damaged].
 */
internal class ChunkSource(chunk: Chunk) {
    /** The texts read so far, by number. Equal texts are one object. */
    private val texts = ArrayList<String>()

    private val inflater = Inflater().apply { setInput(chunk.stored) }
    private var toInflate = chunk.rawLength
    private val buffer = ByteArray(1 shl 16)
    private var at = 0
    private var end = 0

    private val remaining: Int get() = toInflate + (end - at)

    /** Has at least [n] bytes ready from [at]. */
    private fun need(n: Int) {
        if (end - at >= n) return
        buffer.copyInto(buffer, 0, at, end)
        end -= at
        at = 0
        while (end < n) {
            val got = inflater.inflate(buffer, end, minOf(buffer.size - end, toInflate))
            if (got == 0) damaged()
            end += got
            toInflate -= got
        }
    }

    private fun number(width: Int): Long {
        need(width)
        var v = 0L
        for (i in 0 until width) v = (v shl 8) or (buffer[at++].toLong() and 0xFF)
        return v
    }

    fun byte(): Byte {
        need(1)
        return buffer[at++]
    }

    fun bool(): Boolean = when (byte().toInt()) {
        0 -> false
        1 -> true
        else -> damaged()
    }

    fun short(): Short = number(2).toShort()

    fun int(): Int = number(4).toInt()

    fun long(): Long = number(8)

    fun float(): Float = Float.fromBits(int())

    /** How many of something follow: at most [max], and no more than the rest of the chunk could hold at [atLeast] bytes each. */
    fun count(max: Int = Int.MAX_VALUE, atLeast: Int = 1): Int {
        val n = int()
        if (n < 0 || n > max || n.toLong() * atLeast > remaining) damaged()
        return n
    }

    /** An entry of an enum, written as its ordinal. */
    fun <E : Enum<E>> pick(entries: List<E>): E = entries.getOrNull(byte().toInt()) ?: damaged()

    fun textOrNull(): String? {
        val number = int()
        if (number == -1) return null
        if (number != texts.size) return texts.getOrNull(number) ?: damaged()
        val length = int()
        if (length < 0 || length > MAX_TEXT || length > remaining) damaged()
        val encoded = ByteArray(length)
        bytes(encoded)
        return encoded.decodeToString().also { texts += it }
    }

    fun text(): String = textOrNull() ?: damaged()

    fun bytes(into: ByteArray, count: Int = into.size) {
        var done = 0
        while (done < count) {
            need(1)
            val n = minOf(count - done, end - at)
            buffer.copyInto(into, done, at, at + n)
            at += n
            done += n
        }
    }

    fun shorts(into: ShortArray, count: Int = into.size) {
        for (i in 0 until count) into[i] = short()
    }

    fun ints(into: IntArray, count: Int = into.size) {
        for (i in 0 until count) into[i] = int()
    }

    fun longs(into: LongArray, count: Int = into.size) {
        for (i in 0 until count) into[i] = long()
    }

    fun floats(into: FloatArray, count: Int = into.size) {
        for (i in 0 until count) into[i] = float()
    }

    /** Fills the first [count] of an array of one of the plain types. */
    fun column(into: Any, count: Int) {
        when (into) {
            is ByteArray -> bytes(into, count)
            is ShortArray -> shorts(into, count)
            is IntArray -> ints(into, count)
            is LongArray -> longs(into, count)
            is FloatArray -> floats(into, count)
            is BooleanArray -> for (i in 0 until count) into[i] = bool()
            else -> error("no way to read ${into.javaClass}")
        }
    }

    /** The chunk must be used up, and its deflated bytes with it. */
    fun finish() {
        if (remaining != 0 || inflater.inflate(buffer, 0, 1) != 0 || !inflater.finished() || inflater.remaining != 0) damaged()
    }

    /** Gives back the memory that the inflater holds outside the heap. */
    fun close() = inflater.end()
}
