package game.perpetual.core.contracts

/** The only source of chance in the simulation. */
interface Rng {
    fun nextLong(): Long

    /** From 0, included, to 1, not included. */
    fun float(): Float

    /** From 0 until [n]. */
    fun int(n: Int): Int

    fun chance(p: Float): Boolean

    fun normal(mean: Float, sd: Float): Float

    /** Everything needed to go on from here later. Reading gives a copy. */
    var state: LongArray
}

/** Each part of the simulation draws from its own stream, so one part never changes the luck of another. */
enum class Stream { WORLD_GEN, ENVIRONMENT, NATURE, BEHAVIOUR, KNOWLEDGE, LIFECYCLE, DISEASE, PERPETUAL, GOD, NAMES }
