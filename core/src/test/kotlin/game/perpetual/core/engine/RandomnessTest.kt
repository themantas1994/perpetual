package game.perpetual.core.engine

import game.perpetual.core.contracts.Stream
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.sqrt

class RandomnessTest {
    private val rng = createRng(seed = 1, stream = Stream.WORLD_GEN)

    /** Published test values for seed 1234567, checked against the reference C code. */
    @Test
    fun `SplitMix64 gives the published values`() {
        val split = SplitMix64(1234567)
        val expected =
            listOf("6457827717110365317", "3203168211198807973", "9817491932198370423", "4593380528125082431", "16408922859458223821")
        assertEquals(expected, List(5) { split.next().toULong().toString() })
    }

    /** Published test values for the state 1, 2, 3, 4, checked against the reference C code. */
    @Test
    fun `xoshiro256 starstar gives the published values`() {
        rng.state = longArrayOf(1, 2, 3, 4)
        val expected = listOf(
            "11520",
            "0",
            "1509978240",
            "1215971899390074240",
            "1216172134540287360",
            "607988272756665600",
            "16172922978634559625",
            "8476171486693032832",
            "10595114339597558777",
            "2904607092377533576",
        )
        assertEquals(expected, List(10) { rng.nextLong().toULong().toString() })
    }

    /** From the reference C code: SplitMix64 started at `seed xor (ordinal * 0x9E3779B97F4A7C15)` fills the state. */
    @Test
    fun `each stream starts from the seed and its ordinal`() {
        fun first(seed: Long, stream: Stream) = createRng(seed, stream).let { r -> List(4) { r.nextLong() } }

        assertEquals(
            listOf(6332780174000220894, -5903468297560500573, 34711071102197583, -7479307899131708693),
            first(20260101, Stream.WORLD_GEN),
        )
        assertEquals(
            listOf(4505960181911801104, 1862993593065049686, -8041770664723202792, 9028298955455997790),
            first(20260101, Stream.ENVIRONMENT),
        )
        assertEquals(
            listOf(625740202610808645, 321603505947693249, -8579972954237760586, -4296680776399784269),
            first(-1, Stream.NAMES),
        )
    }

    @Test
    fun `a restored state goes on where it was`() {
        repeat(10) { rng.normal(0f, 1f) }
        val saved = rng.state
        val expected = List(20) { rng.nextLong() }

        val other = createRng(seed = 99, stream = Stream.GOD)
        other.state = saved

        assertEquals(expected, List(20) { other.nextLong() })
    }

    @Test
    fun `the state is copied in and out`() {
        val given = longArrayOf(1, 2, 3, 4)
        rng.state = given
        given[0] = 7
        rng.state[1] = 7
        assertArrayEquals(longArrayOf(1, 2, 3, 4), rng.state)
    }

    @Test
    fun `a state that could never move is refused`() {
        assertThrows(IllegalArgumentException::class.java) { rng.state = LongArray(4) }
        assertThrows(IllegalArgumentException::class.java) { rng.state = LongArray(3) { 1 } }
    }

    @Test
    fun `int covers 0 until n evenly`() {
        val counts = IntArray(7)
        repeat(70_000) { counts[rng.int(7)]++ }
        assertTrue(counts.all { it in 9_500..10_500 }, counts.joinToString())
        assertEquals(0, rng.int(1))
        assertTrue(List(100) { rng.int(Int.MAX_VALUE) }.all { it >= 0 })
        assertThrows(IllegalArgumentException::class.java) { rng.int(0) }
    }

    @Test
    fun `float stays below 1 and chance follows its probability`() {
        val floats = List(100_000) { rng.float() }
        assertTrue(floats.all { it >= 0f && it < 1f })
        assertEquals(0.5, floats.average(), 0.01)

        assertFalse(List(1_000) { rng.chance(0f) }.any { it })
        assertTrue(List(1_000) { rng.chance(1f) }.all { it })
        assertEquals(0.2, List(100_000) { rng.chance(0.2f) }.count { it } / 100_000.0, 0.01)
    }

    @Test
    fun `the largest draw is still below 1`() {
        // A state whose next result has all its bits set: the inverse of the output step
        val target = java.lang.Long.rotateRight(-1L * inverse(9), 7) * inverse(5)
        rng.state = longArrayOf(1, target, 0, 0)
        assertEquals(1f - 1f / (1 shl 24), rng.float())
    }

    @Test
    fun `normal has the asked mean and spread`() {
        val draws = List(100_000) { rng.normal(120f, 5f).toDouble() }
        val mean = draws.average()
        val sd = sqrt(draws.sumOf { (it - mean) * (it - mean) } / draws.size)
        assertEquals(120.0, mean, 0.1)
        assertEquals(5.0, sd, 0.1)
        assertEquals(0.683, draws.count { abs(it - 120) < 5 } / 100_000.0, 0.01)
        assertEquals(3f, rng.normal(3f, 0f))
    }

    @Test
    fun `streams differ`() {
        assertEquals(Stream.entries.size, Stream.entries.map { createRng(1, it).nextLong() }.toSet().size)
        assertNotEquals(createRng(1, Stream.GOD).nextLong(), createRng(2, Stream.GOD).nextLong())
    }

    /** The number that undoes a multiplication by the odd [x], modulo 2^64. */
    private fun inverse(x: Long): Long {
        var y = x
        repeat(6) { y *= 2 - x * y }
        return y
    }
}
