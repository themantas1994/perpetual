package game.perpetual.core.save

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tick
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater

/** The app supplies the time, because the simulation never asks for it. */
class SaveMeta(val savedAtMillis: Long, val gameVersion: String)

/** What the list of saved worlds shows. It is read without loading the world. */
class SaveHeader(
    val name: String,
    val tick: Tick,
    val seed: Long,
    val side: Int,
    val people: Int,
    val gameVersion: String,
    val treeVersion: Int,
    val savedAtMillis: Long,
)

/** The save format of spec 9.7. It reads and writes streams; files, backups and slots are the app's business. */
object SaveCodec {
    private val MAGIC = "PPW1".encodeToByteArray()
    private const val END = "DONE"
    private const val MAX_HEADER = 1 shl 20
    private const val MAX_CHUNK = 200 * 1024 * 1024

    /** More than any version has, so that a file cannot make the list of chunks grow without end. */
    private const val MAX_CHUNKS = 32

    /** `Humans.known` holds this many nodes. */
    private const val MAX_NODES = IdMatch.KNOWN_LONGS * Long.SIZE_BITS

    /** An action's index is kept in a Short. */
    private const val MAX_ACTIONS = Short.MAX_VALUE.toInt()

    private val CHUNKS = setOf("SEED", "WRLD", "LIFE", "HUMN", "MIND", "SOUL", "SETL", "CHRN", "RAND")

    /** Writes [s] and leaves [out] open. It throws, and writes no usable file, if [s] holds more than a save can. */
    fun write(s: SimState, rng: Map<Stream, LongArray>, meta: SaveMeta, out: OutputStream) {
        require(s.tree.nodes.size <= MAX_NODES && s.tree.actions.size <= MAX_ACTIONS) { "the tree is too large to save" }
        val header = header(s, meta).toString().encodeToByteArray()
        require(header.size <= MAX_HEADER) { "a header of ${header.size} bytes" }
        val start = ByteSink()
        start.bytes(MAGIC)
        start.short(Migrations.current)
        start.short(0) // flags: none yet
        start.int(header.size)
        start.bytes(header)
        out.write(start.bytes, 0, start.size)

        val chunks = ChunkWriter(out)
        try {
            chunks.write("SEED") { writeSeed(s, crc(header)) }
            chunks.write("WRLD") { writeWorld(s) }
            chunks.write("LIFE") { writeLife(s) }
            chunks.write("HUMN") { writeHumans(s) }
            chunks.write("MIND") { writeMinds(s) }
            chunks.write("SOUL") { writeSouls(s) }
            chunks.write("SETL") { writeSettlements(s) }
            chunks.write("CHRN") { writeChronicle(s) }
            chunks.write("RAND") { writeRandom(rng) }
            chunks.end()
        } finally {
            chunks.close()
        }
    }

    /** Makes a new world from [input]. It never throws: every fault comes back as [LoadResult.Failed]. */
    fun read(input: InputStream, tree: TechTree): LoadResult = try {
        load(input, tree)
    } catch (e: Unreadable) {
        LoadResult.Failed(e.reason)
    } catch (e: IOException) {
        LoadResult.Failed(SaveError.IO)
    } catch (e: DataFormatException) {
        LoadResult.Failed(SaveError.DAMAGED)
    } catch (e: RuntimeException) {
        // What a constructor or `add` refuses, such as a person who is there twice
        LoadResult.Failed(SaveError.DAMAGED)
    } catch (e: StackOverflowError) {
        // A header of brackets inside brackets
        LoadResult.Failed(SaveError.DAMAGED)
    } catch (e: OutOfMemoryError) {
        // All that was made so far is let go of here, so there is room to say so
        LoadResult.Failed(SaveError.TOO_LARGE)
    }

    /** Null if the header cannot be read. */
    fun readHeader(input: InputStream): SaveHeader? = try {
        input.version()
        input.short() // flags
        parse(input.header()).let {
            SaveHeader(
                name = it.text("name"),
                tick = it.number("tick").toInt(),
                seed = it.number("seed"),
                side = it.number("side").toInt(),
                people = it.number("people").toInt(),
                gameVersion = it.text("gameVersion"),
                treeVersion = it.number("treeVersion").toInt(),
                savedAtMillis = it.number("savedAt"),
            )
        }
    } catch (e: Exception) {
        null
    } catch (e: StackOverflowError) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun load(input: InputStream, tree: TechTree): LoadResult {
        val version = input.version()
        if (version > Migrations.current) throw Unreadable(SaveError.TOO_NEW)
        if (version < 1 || input.short() != 0) damaged()
        val header = input.header()
        val file = SaveFile(parse(header), input.chunks())
        Migrations.bringUpToDate(file, version)
        if (file.chunks.keys != CHUNKS) damaged()

        val ids = IdMatch(file.header.list("nodes", MAX_NODES), file.header.list("actions", MAX_ACTIONS), tree)
        val seen = mutableMapOf<String, String>()
        val state = file.read("SEED", seen) { readSeed(ids, crc(header)) }
        file.read("WRLD", seen) { readWorld(state) }
        file.read("LIFE", seen) { readLife(state) }
        file.read("HUMN", seen) { readHumans(state, ids) }
        file.read("MIND", seen) { readMinds(state) }
        file.read("SOUL", seen) { readSouls(state, ids) }
        file.read("SETL", seen) { readSettlements(state, ids) }
        file.read("CHRN", seen) { readChronicle(state, ids) }
        val rng = file.read("RAND", seen) { readRandom() }
        return LoadResult.Loaded(state, rng, ids.report)
    }

    private inline fun <T> SaveFile.read(id: String, seen: MutableMap<String, String>, body: ChunkSource.() -> T): T {
        val source = ChunkSource(chunks.getValue(id), seen)
        try {
            return source.body().also { source.finish() }
        } finally {
            source.close()
        }
    }

    private fun header(s: SimState, meta: SaveMeta): JsonObject = buildJsonObject {
        put("name", s.name)
        put("tick", s.tick)
        put("seed", s.spec.seed)
        put("side", s.spec.side)
        put("people", s.humans.count)
        put("gameVersion", meta.gameVersion)
        put("treeVersion", s.tree.version)
        put("savedAt", meta.savedAtMillis)
        put("nodes", JsonArray(s.tree.nodes.map { JsonPrimitive(it.id) }))
        put("actions", JsonArray(s.tree.actions.map { JsonPrimitive(it.id) }))
    }

    private fun parse(header: ByteArray): JsonObject = Json.parseToJsonElement(header.decodeToString()).jsonObject

    private fun JsonObject.value(key: String): JsonPrimitive = get(key)?.jsonPrimitive ?: damaged()

    private fun JsonObject.text(key: String): String = value(key).takeIf { it.isString }?.content ?: damaged()

    private fun JsonObject.number(key: String): Long = value(key).long

    private fun JsonObject.list(key: String, max: Int): List<String> {
        val entries = get(key)?.jsonArray ?: damaged()
        if (entries.size > max) damaged()
        return entries.map { entry -> entry.jsonPrimitive.takeIf { it.isString }?.content ?: damaged() }
    }

    /** Checks the magic and returns the format version. */
    private fun InputStream.version(): Int {
        val magic = ByteArray(MAGIC.size)
        var got = 0
        while (got < magic.size) {
            val n = read(magic, got, magic.size - got)
            if (n < 0) break
            got += n
        }
        if (got < magic.size || !magic.contentEquals(MAGIC)) throw Unreadable(SaveError.NOT_A_SAVE)
        return short()
    }

    private fun InputStream.header(): ByteArray {
        val length = unsigned()
        if (length > MAX_HEADER) damaged()
        return next(length.toInt())
    }

    /** The chunks up to the end mark, each checked against its CRC. What follows the end mark is left alone. */
    private fun InputStream.chunks(): LinkedHashMap<String, Chunk> {
        val chunks = LinkedHashMap<String, Chunk>()
        while (true) {
            val id = next(4).decodeToString()
            val rawLength = unsigned()
            val storedLength = unsigned()
            val crc = unsigned()
            if (id == END) {
                if (rawLength != 0L || storedLength != 0L || crc != 0L) damaged()
                return chunks
            }
            if (rawLength > MAX_CHUNK || storedLength > MAX_CHUNK || chunks.size >= MAX_CHUNKS) damaged()
            val stored = next(storedLength.toInt())
            if (crc(stored) != crc.toInt() || chunks.put(id, Chunk(rawLength.toInt(), stored)) != null) damaged()
        }
    }

    /** The next [length] bytes. Room is made as they arrive, so a wrong length in a short file costs nothing. */
    private fun InputStream.next(length: Int): ByteArray {
        var bytes = ByteArray(minOf(length, 1 shl 16))
        var got = 0
        while (got < length) {
            if (got == bytes.size) bytes = bytes.copyOf(minOf(length, bytes.size * 2))
            val n = read(bytes, got, bytes.size - got)
            if (n < 0) damaged()
            got += n
        }
        return bytes
    }

    private fun InputStream.short(): Int = next(2).fold(0) { v, b -> (v shl 8) or (b.toInt() and 0xFF) }

    private fun InputStream.unsigned(): Long = next(4).fold(0L) { v, b -> (v shl 8) or (b.toLong() and 0xFF) }

    private fun crc(bytes: ByteArray, count: Int = bytes.size): Int = CRC32().apply { update(bytes, 0, count) }.value.toInt()

    /** Deflates one chunk after another, with the fastest setting: a save holds up the simulation (spec 9.8). */
    private class ChunkWriter(private val out: OutputStream) {
        private val deflater = Deflater(Deflater.BEST_SPEED)
        private val raw = ByteSink()
        private val packed = ByteSink()
        private val start = ByteSink()
        private val buffer = ByteArray(1 shl 16)

        fun write(id: String, fill: ByteSink.() -> Unit) {
            raw.clear()
            raw.fill()
            require(raw.size <= MAX_CHUNK) { "the chunk $id is too large to read again" }
            deflater.reset()
            deflater.setInput(raw.bytes, 0, raw.size)
            deflater.finish()
            packed.clear()
            while (!deflater.finished()) packed.bytes(buffer, deflater.deflate(buffer))
            head(id, raw.size, packed.size, crc(packed.bytes, packed.size))
            out.write(packed.bytes, 0, packed.size)
        }

        fun end() = head(END, 0, 0, 0)

        private fun head(id: String, rawLength: Int, storedLength: Int, crc: Int) {
            start.clear()
            start.bytes(id.encodeToByteArray())
            start.int(rawLength)
            start.int(storedLength)
            start.int(crc)
            out.write(start.bytes, 0, start.size)
        }

        fun close() = deflater.end()
    }
}

sealed interface LoadResult {
    class Loaded(val state: SimState, val rng: Map<Stream, LongArray>, val report: List<String>) : LoadResult

    class Failed(val reason: SaveError) : LoadResult
}

enum class SaveError { NOT_A_SAVE, TOO_NEW, DAMAGED, TOO_LARGE, IO }
