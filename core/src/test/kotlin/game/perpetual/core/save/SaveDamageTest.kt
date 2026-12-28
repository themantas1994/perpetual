package game.perpetual.core.save

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** T-SAV-1, the part with bad files. A read gives a [SaveError] and throws nothing; it is handed no state that it could change. */
class SaveDamageTest {
    private val state = savedFullState()
    private val tree: TechTree = state.tree
    private val bytes = save(state)

    private fun assertFails(reason: SaveError, file: ByteArray, what: String = "") {
        val result = load(file, tree)
        assertEquals(reason, (result as? LoadResult.Failed)?.reason, what)
    }

    @Test
    fun `garbage is not a save`() {
        assertFails(SaveError.NOT_A_SAVE, ByteArray(0))
        assertFails(SaveError.NOT_A_SAVE, "PPW".toByteArray())
        assertFails(SaveError.NOT_A_SAVE, "PPW2 and then something".toByteArray())
        assertFails(SaveError.NOT_A_SAVE, ByteArray(5_000) { (it * 31).toByte() })
    }

    @Test
    fun `a newer version is too new, whatever else it holds`() {
        assertFails(SaveError.TOO_NEW, changed(bytes) { version = 2 })
        assertFails(SaveError.TOO_NEW, changed(bytes) { version = 0xFFFF })
        assertFails(SaveError.TOO_NEW, "PPW1".toByteArray() + byteArrayOf(0, 9, 1, 2, 3))
    }

    @Test
    fun `a version of 0 and unknown flags are damage`() {
        assertFails(SaveError.DAMAGED, changed(bytes) { version = 0 })
        assertFails(SaveError.DAMAGED, changed(bytes) { flags = 1 })
    }

    @Test
    fun `a file that is cut off anywhere is damaged`() {
        for (length in 4 until bytes.size) {
            assertFails(SaveError.DAMAGED, bytes.copyOf(length), "cut at $length of ${bytes.size}")
            SaveCodec.readHeader(ByteArrayInputStream(bytes, 0, length))
        }
    }

    @Test
    fun `a chunk with a wrong CRC is damaged`() {
        for (id in Parts(bytes).chunks.dropLast(1).map { it.id }) {
            val file = changed(bytes) { chunk(id).let { it.stored[it.stored.size / 2]++ } }
            assertFails(SaveError.DAMAGED, file, id)
        }
    }

    @Test
    fun `no single changed byte loads as another world`() {
        val small = makeState().apply { makeHuman() }
        for ((state, step) in listOf<Pair<SimState, Int>>(small to 1, this.state to 7)) {
            val file = save(state)
            val expected = stateHash(state)
            for (i in file.indices step step) {
                for (bit in listOf(1, 0x80)) {
                    val damaged = file.copyOf().also { it[i] = (it[i].toInt() xor bit).toByte() }
                    val result = load(damaged, state.tree)
                    if (result is LoadResult.Loaded) assertEquals(expected, stateHash(result.state), "byte $i of ${file.size}")
                }
            }
        }
    }

    @Test
    fun `a chunk that is missing, twice there or unknown is damaged`() {
        for (id in Parts(bytes).chunks.dropLast(1).map { it.id }) {
            assertFails(SaveError.DAMAGED, changed(bytes) { chunks.remove(chunk(id)) }, "without $id")
            assertFails(SaveError.DAMAGED, changed(bytes) { chunks.add(0, chunk(id)) }, "$id twice")
            assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).id = "WHAT" }, "$id renamed")
        }
        assertFails(SaveError.DAMAGED, changed(bytes) { chunks.removeAt(chunks.lastIndex) }, "without DONE")
    }

    @Test
    fun `lengths that do not fit are damaged, also the ones too large to hold`() {
        val huge = listOf(201L * 1024 * 1024, 0x7FFFFFFFL, 0xFFFFFFFFL)
        for (id in listOf("SEED", "HUMN", "CHRN", "DONE")) {
            for (length in huge) {
                assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).rawLength = length }, "$id raw $length")
                assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).storedLength = length }, "$id stored $length")
            }
        }
        for (id in Parts(bytes).chunks.dropLast(1).map { it.id }) {
            assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).rawLength-- }, "$id one short")
            assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).rawLength++ }, "$id one long")
            // A CRC and lengths that fit, around content that does not
            assertFails(SaveError.DAMAGED, changedContent(bytes, id) { it + 0 }, "$id with a byte too many")
            assertFails(SaveError.DAMAGED, changedContent(bytes, id) { it.copyOf(it.size - 1) }, "$id with a byte too few")
            assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).pack(chunk(id).stored + 0) }, "$id with more after it")
            assertFails(SaveError.DAMAGED, changed(bytes) { chunk(id).pack(ByteArray(40) { 0x55 }) }, "$id not deflated")
        }
        assertFails(SaveError.DAMAGED, bytes.withInt(8, Int.MAX_VALUE), "header length")
        assertFails(SaveError.DAMAGED, bytes.withInt(8, -1), "header length")
    }

    @Test
    fun `a count over a hard limit is damaged`() {
        // These chunks begin with the number of their first kind of thing
        val limits = mapOf(
            "WRLD" to 200,
            "LIFE" to 24,
            "HUMN" to 10_000,
            "MIND" to 10_000,
            "SETL" to 512,
            "RAND" to 10,
        )
        for ((id, limit) in limits) {
            for (count in listOf(limit + 1, Int.MAX_VALUE, -1)) {
                assertFails(SaveError.DAMAGED, changedContent(bytes, id) { it.withInt(0, count) }, "$count in $id")
            }
        }
        for (id in listOf("SOUL", "CHRN")) {
            for (count in listOf(Int.MAX_VALUE, -1)) {
                assertFails(SaveError.DAMAGED, changedContent(bytes, id) { it.withInt(0, count) }, "$count in $id")
            }
        }
    }

    @Test
    fun `a person who is there twice is damaged`() {
        val two = makeState().apply { repeat(2) { makeHuman() } }
        // HUMN: the number of people, then their ids
        val file = changedContent(save(two), "HUMN") { it.withInt(8, two.humans.id[0]) }
        assertFails(SaveError.DAMAGED, file)
    }

    @Test
    fun `random bytes in a chunk that passes its CRC never make read throw`() {
        val random = java.util.Random(1)
        for (id in Parts(bytes).chunks.dropLast(1).map { it.id }) {
            repeat(300) {
                val file = changedContent(bytes, id) { content ->
                    content.copyOf().also { repeat(1 + random.nextInt(6)) { _ -> it[random.nextInt(it.size)] = random.nextInt().toByte() } }
                }
                load(file, tree)
            }
        }
    }

    @Test
    fun `a header that is not what it should be is damaged`() {
        val headers = listOf("", "null", "[]", "{}", "{\"name\":1}", "[".repeat(500_000), "{\"a\":".repeat(100_000))
        for (header in headers) {
            val file = changed(bytes) { this.header = header.toByteArray() }
            assertFails(SaveError.DAMAGED, file, header.take(20))
            assertNull(SaveCodec.readHeader(ByteArrayInputStream(file)), header.take(20))
        }
    }

    @Test
    fun `a failing stream gives IO`() {
        val broken = object : InputStream() {
            private val good = ByteArrayInputStream(bytes, 0, 200)

            override fun read(): Int = good.read().also { if (it < 0) throw IOException("card pulled out") }

            override fun read(b: ByteArray, off: Int, len: Int): Int =
                good.read(b, off, len).also { if (it < 0) throw IOException("card pulled out") }
        }
        assertEquals(SaveError.IO, (SaveCodec.read(broken, tree) as LoadResult.Failed).reason)
        assertNull(
            SaveCodec.readHeader(object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            }),
        )
    }

    @Test
    fun `a stream that hands out one byte at a time loads`() {
        val slow = object : InputStream() {
            private val good = ByteArrayInputStream(bytes)

            override fun read(): Int = good.read()

            override fun read(b: ByteArray, off: Int, len: Int): Int = good.read(b, off, minOf(len, 1))
        }
        assertEquals(stateHash(state), stateHash((SaveCodec.read(slow, tree) as LoadResult.Loaded).state))
    }

    @Test
    fun `reading a damaged file does not touch the world that was open`() {
        val open = makeFullState()
        val before = stateHash(open)
        load(bytes.copyOf(bytes.size - 1), open.tree)
        load(bytes, open.tree)
        assertEquals(before, stateHash(open))
    }
}
