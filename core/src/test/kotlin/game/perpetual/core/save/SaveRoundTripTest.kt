package game.perpetual.core.save

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Stream
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream

/** T-SAV-1, the part with good files: what is read equals what was written. */
class SaveRoundTripTest {
    @Test
    fun `a state with something in every field comes back equal`() {
        val state = makeFullState()
        val before = stateHash(state)

        val result = loaded(save(state), state.tree)

        assertEquals(before, stateHash(state), "writing changed the state")
        assertEquals(before, stateHash(result.state))
        assertEquals(emptyList<String>(), result.report)
    }

    @Test
    fun `a new world with nothing in it comes back equal`() {
        val state = makeState()
        assertEquals(stateHash(state), stateHash(loaded(save(state, emptyMap()), state.tree).state))
    }

    @Test
    fun `people and animals keep their slots and are found by id`() {
        val state = makeState()
        val ids = List(5) { state.makeHuman { slot -> health[slot] = 10f + slot } }
        state.humans.remove(state.humans.slotOf(ids[1]))
        for (id in 900..904) state.animals.add(id)
        state.animals.remove(state.animals.slotOf(901))

        val back = loaded(save(state), state.tree).state

        assertEquals(stateHash(state), stateHash(back))
        for (id in ids) assertEquals(state.humans.slotOf(id), back.humans.slotOf(id), "person $id")
        for (id in 900..904) assertEquals(state.animals.slotOf(id), back.animals.slotOf(id), "animal $id")
    }

    @Test
    fun `10,000 living people and the mind of one who has just died save and load equal`() {
        // A player who is paused at the cap can kill one person and place another: `kill` leaves the mind until the next tick
        val state = makeState()
        repeat(Limits.MAX_HUMANS) { state.makeHuman() }
        state.minds[state.nextId++] = Mind(ArrayList(), ArrayList(), IntArray(0))
        assertEquals(Limits.MAX_HUMANS + 1, state.minds.size)

        val back = loaded(save(state), state.tree).state

        assertEquals(stateHash(state), stateHash(back))
    }

    @Test
    fun `random states come back, and a stream that was not saved stays out`() {
        val state = makeState()
        val rng = someRng().filterKeys { it != Stream.GOD }

        val back = loaded(save(state, rng), state.tree).rng

        assertEquals(rng.keys, back.keys)
        for ((stream, numbers) in rng) assertArrayEquals(numbers, back[stream], "$stream")
    }

    @Test
    fun `the header can be read without the rest of the file`() {
        val state = makeFullState()
        val bytes = save(state)
        val headerEnd = 12 + Parts(bytes).header.size

        val header = SaveCodec.readHeader(ByteArrayInputStream(bytes, 0, headerEnd))!!

        assertEquals("Ireka's World", header.name)
        assertEquals(77_777, header.tick)
        assertEquals(state.spec.seed, header.seed)
        assertEquals(16, header.side)
        assertEquals(3, header.people)
        assertEquals("0.1.0", header.gameVersion)
        assertEquals(2, header.treeVersion)
        assertEquals(1_798_444_800_123, header.savedAtMillis)
    }

    @Test
    fun `the file is laid out as the spec says`() {
        val parts = Parts(save(makeFullState()))

        assertEquals("PPW1", String(parts.magic, Charsets.US_ASCII))
        assertEquals(1, parts.version)
        assertEquals(0, parts.flags)
        assertEquals(
            listOf("SEED", "WRLD", "LIFE", "HUMN", "MIND", "SOUL", "SETL", "CHRN", "RAND", "DONE"),
            parts.chunks.map { it.id },
        )
        for (c in parts.chunks.dropLast(1)) {
            assertEquals(c.content.size.toLong(), c.rawLength, c.id)
            assertEquals(java.util.zip.CRC32().apply { update(c.stored) }.value, c.crc, c.id)
        }
        assertEquals(0L, parts.chunks.last().rawLength + parts.chunks.last().storedLength + parts.chunks.last().crc)
    }

    @Test
    fun `a file with no header gives no header`() {
        assertNull(SaveCodec.readHeader(ByteArrayInputStream(ByteArray(0))))
        assertNull(SaveCodec.readHeader(ByteArrayInputStream("not a save at all".toByteArray())))
    }
}
