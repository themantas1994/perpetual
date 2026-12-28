package game.perpetual.core.save

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.makeFullState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

val meta = SaveMeta(savedAtMillis = 1_798_444_800_123, gameVersion = "0.1.0")

/** A random state for every stream, each a few draws on. */
fun someRng(seed: Long = 5): Map<Stream, LongArray> = Stream.entries.associateWith { stream ->
    createRng(seed, stream).apply { repeat(stream.ordinal + 1) { nextLong() } }.state
}

fun save(state: SimState, rng: Map<Stream, LongArray> = someRng()): ByteArray =
    ByteArrayOutputStream().also { SaveCodec.write(state, rng, meta, it) }.toByteArray()

fun load(bytes: ByteArray, tree: TechTree): LoadResult = SaveCodec.read(ByteArrayInputStream(bytes), tree)

fun loaded(bytes: ByteArray, tree: TechTree): LoadResult.Loaded = when (val result = load(bytes, tree)) {
    is LoadResult.Loaded -> result
    is LoadResult.Failed -> throw AssertionError("not loaded: ${result.reason}")
}

/**
 * The full state as a save gives it back. Only events with `keep` reach a chronicle, so the file does not say it there (spec 9.7).
 */
fun savedFullState(): SimState = makeFullState().apply {
    chronicle.replaceAll {
        game.perpetual.core.contracts.SimEvent(
            it.tick, it.kind, it.actor, it.other, it.tile, it.tag, it.actorName, it.otherName, keep = true,
        )
    }
}

/** A save taken apart as spec 9.7 lays it out, so that a test can change one thing and put it together again. */
class Parts(bytes: ByteArray) {
    var magic = bytes.copyOfRange(0, 4)
    var version: Int
    var flags: Int
    var header: ByteArray
    val chunks = ArrayList<Chunk>()

    class Chunk(var id: String, var rawLength: Long, var storedLength: Long, var crc: Long, var stored: ByteArray) {
        /** What is in the chunk before deflating. */
        var content: ByteArray
            get() = InflaterInputStream(ByteArrayInputStream(stored)).readBytes()
            set(value) {
                val packed = ByteArrayOutputStream()
                DeflaterOutputStream(packed).use { it.write(value) }
                rawLength = value.size.toLong()
                pack(packed.toByteArray())
            }

        /** Puts [bytes] in as they are, with a length and a CRC that fit. */
        fun pack(bytes: ByteArray) {
            stored = bytes
            storedLength = bytes.size.toLong()
            crc = CRC32().apply { update(bytes) }.value
        }
    }

    init {
        val input = DataInputStream(ByteArrayInputStream(bytes, 4, bytes.size - 4))
        version = input.readUnsignedShort()
        flags = input.readUnsignedShort()
        header = ByteArray(input.readInt()).also(input::readFully)
        do {
            val id = String(ByteArray(4).also(input::readFully), Charsets.US_ASCII)
            val rawLength = input.readInt().toLong()
            val storedLength = input.readInt()
            val crc = input.readInt().toLong() and 0xFFFFFFFFL
            chunks += Chunk(id, rawLength, storedLength.toLong(), crc, ByteArray(storedLength).also(input::readFully))
        } while (id != "DONE")
    }

    fun chunk(id: String): Chunk = chunks.first { it.id == id }

    fun bytes(): ByteArray {
        val all = ByteArrayOutputStream()
        val out = DataOutputStream(all)
        out.write(magic)
        out.writeShort(version)
        out.writeShort(flags)
        out.writeInt(header.size)
        out.write(header)
        for (c in chunks) {
            out.write(c.id.toByteArray(Charsets.US_ASCII))
            out.writeInt(c.rawLength.toInt())
            out.writeInt(c.storedLength.toInt())
            out.writeInt(c.crc.toInt())
            out.write(c.stored)
        }
        return all.toByteArray()
    }
}

/** A copy of [bytes] with [change] made to its parts. */
fun changed(bytes: ByteArray, change: Parts.() -> Unit): ByteArray = Parts(bytes).apply(change).bytes()

/** A copy of [bytes] with [change] made to the content of the chunk [id]. */
fun changedContent(bytes: ByteArray, id: String, change: (ByteArray) -> ByteArray): ByteArray =
    changed(bytes) { chunk(id).let { it.content = change(it.content) } }

/** A copy with the four bytes at [at] set to [value], big-endian. */
fun ByteArray.withInt(at: Int, value: Int): ByteArray = copyOf().also { for (i in 0..3) it[at + i] = (value ushr (24 - 8 * i)).toByte() }
