package game.perpetual.core.humans.memory

import game.perpetual.core.fixtures.makeState
import game.perpetual.core.humans.remember
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** How many memories are kept, which go first, and how they fade (4.15). */
class MemoryKeepTest {
    @Test
    fun `an ordinary person keeps 100 memories, and a lighter newcomer is the one dropped`() {
        val state = makeState()
        val id = state.person()
        repeat(100) { remember(state, id, memoryOf(it, weight = 50f)) }
        remember(state, id, memoryOf(100, weight = 10f))

        val kept = state.minds.getValue(id).memories
        assertEquals(100, kept.size)
        assertFalse(kept.any { it.tick == 100 })
    }

    @Test
    fun `at 101 the lightest goes, and between equal weights the oldest goes`() {
        val state = makeState()
        val id = state.person()
        repeat(100) { remember(state, id, memoryOf(it, weight = 50f)) }
        remember(state, id, memoryOf(100, weight = 60f))

        val kept = state.minds.getValue(id).memories
        assertEquals(100, kept.size)
        assertFalse(kept.any { it.tick == 0 })
        assertTrue(kept.any { it.tick == 1 })
        assertTrue(kept.any { it.tick == 100 })
    }

    @Test
    fun `the lightest is dropped even when it is not the newest`() {
        val state = makeState()
        val id = state.person()
        repeat(99) { remember(state, id, memoryOf(it, weight = 70f)) }
        remember(state, id, memoryOf(99, weight = 20f))
        remember(state, id, memoryOf(100, weight = 80f))

        val kept = state.minds.getValue(id).memories
        assertEquals(100, kept.size)
        assertFalse(kept.any { it.weight == 20f })
        assertEquals(1, kept.count { it.weight == 80f })
    }

    @Test
    fun `a Perpetual keeps every memory`() {
        val state = makeState()
        val id = state.person()
        state.addSoul(700)
        state.humans.soul[state.slot(id)] = 700
        repeat(150) { remember(state, id, memoryOf(it, weight = 50f)) }

        assertEquals(150, state.minds.getValue(id).memories.size)
    }

    @Test
    fun `a soul keeps 1000 memories and the lightest go first`() {
        val state = makeState()
        state.addSoul(800, List(1005) { memoryOf(it, weight = it.toFloat()) })
        state.runMemory(1)

        val kept = state.souls.single { it.id == 800 }.memories
        assertEquals(1000, kept.size)
        assertEquals(5f, kept.minOf { it.weight })
        assertFalse(kept.any { it.weight < 5f })
    }

    @Test
    fun `a soul under 1000 memories keeps all of them`() {
        val state = makeState()
        state.addSoul(801, List(999) { memoryOf(it, weight = 1f) })
        state.runMemory(1)

        assertEquals(999, state.souls.single { it.id == 801 }.memories.size)
    }

    @Test
    fun `an ordinary memory fades by 3 times 1 point 5 minus memory each year`() {
        val state = makeState()
        val id = state.person()
        state.setMemoryTrait(id, 0.5f)
        remember(state, id, memoryOf(0, weight = 50f))

        state.runMemory(365)
        assertEquals(47f, state.minds.getValue(id).memories.single().weight, 1e-4f)
        state.runMemory(730)
        assertEquals(44f, state.minds.getValue(id).memories.single().weight, 1e-4f)
    }

    @Test
    fun `a memory of 0 fades 4 point 5 a year and a memory of 1 fades 1 point 5`() {
        val state = makeState()
        val forgetful = state.person()
        val gifted = state.person()
        state.setMemoryTrait(forgetful, 0f)
        state.setMemoryTrait(gifted, 1f)
        remember(state, forgetful, memoryOf(0, weight = 50f))
        remember(state, gifted, memoryOf(0, weight = 50f))

        state.runMemory(365)
        assertEquals(45.5f, state.minds.getValue(forgetful).memories.single().weight, 1e-4f)
        assertEquals(48.5f, state.minds.getValue(gifted).memories.single().weight, 1e-4f)
    }

    @Test
    fun `memories of 90 or more do not fade, and a fading one stops at 0`() {
        val state = makeState()
        val id = state.person()
        state.setMemoryTrait(id, 0f)
        remember(state, id, memoryOf(0, weight = 90f))
        remember(state, id, memoryOf(1, weight = 95f))
        remember(state, id, memoryOf(2, weight = 1f))

        state.runMemory(365)
        val weights = state.minds.getValue(id).memories.map { it.weight }
        assertEquals(listOf(90f, 95f, 0f), weights)
    }

    @Test
    fun `memories fade only at a year's turn, not between`() {
        val state = makeState()
        val id = state.person()
        remember(state, id, memoryOf(0, weight = 50f))

        state.runMemory(100)
        assertEquals(50f, state.minds.getValue(id).memories.single().weight)
    }

    @Test
    fun `a Perpetual's memories do not fade`() {
        val state = makeState()
        val id = state.person()
        state.addSoul(702)
        state.humans.soul[state.slot(id)] = 702
        state.setMemoryTrait(id, 0f)
        remember(state, id, memoryOf(0, weight = 50f))

        state.runMemory(365)
        assertEquals(50f, state.minds.getValue(id).memories.single().weight)
    }

    @Test
    fun `remember does nothing for someone who is not alive`() {
        val state = makeState()
        remember(state, 9999, memoryOf(0, weight = 50f))
        assertFalse(state.minds.containsKey(9999))
    }
}
