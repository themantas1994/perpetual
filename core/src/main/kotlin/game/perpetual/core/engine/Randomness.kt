package game.perpetual.core.engine

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Stream

/** The random numbers of one [stream] of the world with this [seed] (spec 11.1). */
fun createRng(seed: Long, stream: Stream): Rng {
    val start = SplitMix64(seed xor (stream.ordinal * SplitMix64.GAMMA))
    return Xoshiro256(LongArray(4) { start.next() })
}

/** xoshiro256** by David Blackman and Sebastiano Vigna. */
private class Xoshiro256(start: LongArray) : Rng {
    private var s0 = 0L
    private var s1 = 0L
    private var s2 = 0L
    private var s3 = 0L

    override var state: LongArray
        get() = longArrayOf(s0, s1, s2, s3)
        set(value) {
            require(value.size == 4) { "a state has 4 numbers, not ${value.size}" }
            require(value.any { it != 0L }) { "a state of zeros only ever gives zeros" }
            s0 = value[0]
            s1 = value[1]
            s2 = value[2]
            s3 = value[3]
        }

    init {
        state = start
    }

    override fun nextLong(): Long {
        val result = (s1 * 5).rotateLeft(7) * 9
        val t = s1 shl 17
        s2 = s2 xor s0
        s3 = s3 xor s1
        s1 = s1 xor s2
        s0 = s0 xor s3
        s2 = s2 xor t
        s3 = s3.rotateLeft(45)
        return result
    }

    /** The 24 bits that a float can hold exactly, so the result never rounds up to 1. */
    override fun float(): Float = (nextLong() ushr 40) * (1f / (1 shl 24))

    /** Lemire's method: the high half of a 32-bit draw times [n], drawn again in the few cases that would favour some results. */
    override fun int(n: Int): Int {
        require(n > 0) { "cannot draw from 0 until $n" }
        var product = (nextLong() ushr 32) * n
        if ((product and LOW_HALF) < n) {
            val unfair = ((1L shl 32) - n) % n
            while ((product and LOW_HALF) < unfair) product = (nextLong() ushr 32) * n
        }
        return (product ushr 32).toInt()
    }

    override fun chance(p: Float): Boolean = float() < p

    /** Marsaglia's polar method. The second number it gives is dropped, so that [state] holds everything. */
    override fun normal(mean: Float, sd: Float): Float {
        while (true) {
            val u = 2 * double() - 1
            val v = 2 * double() - 1
            val s = u * u + v * v
            if (s > 0 && s < 1) return (mean + sd * u * StrictMath.sqrt(-2 * StrictMath.log(s) / s)).toFloat()
        }
    }

    private fun double(): Double = (nextLong() ushr 11) * (1.0 / (1L shl 53))

    private companion object {
        const val LOW_HALF = 0xFFFFFFFFL
    }
}

/** SplitMix64 by Sebastiano Vigna, which turns one number into a whole starting state. */
internal class SplitMix64(private var x: Long) {
    fun next(): Long {
        x += GAMMA
        var z = x
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    companion object {
        const val GAMMA = -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
    }
}
