package game.perpetual.core.humans

/**
 * The numbers of genes, names and looks (spec 4.1, 4.2 and 3.4). These repeat rules of the spec, so they are not marked (T).
 * The order of `traits` is `Trait`; the order of `tolerance` is `Tol`.
 */
object GeneRates {
    const val TRAITS = 8
    const val LOOKS = 6
    const val TOLERANCES = 5

    /** Founders' traits and looks: normal(mean, sd), clamped to 0 to 1. */
    const val TRAIT_MEAN = 0.5f
    const val TRAIT_SD = 0.15f

    /** A child's trait or look: the parents' average plus normal(0, sd), clamped to 0 to 1. */
    const val TRAIT_CHILD_SD = 0.08f

    /** Founders' maximum age: normal(mean, sd), clamped to min to max. */
    const val AGE_MEAN = 120f
    const val AGE_SD = 5f
    const val AGE_MIN = 108f
    const val AGE_MAX = 132f

    /** A child's maximum age: the parents' average plus normal(0, sd), clamped to min to max. */
    const val AGE_CHILD_SD = 3f

    /** Founders' tolerances: the start value, plus normal(0, sd). Oxygen minimum is not drawn: it is always [OXYGEN_MIN]. */
    const val TOLERANCE_FOUNDER_SD = 0.1f

    /** Warmth minimum, warmth maximum, oxygen minimum, poison maximum and salt maximum, by `Tol` order. */
    val TOLERANCE_START = floatArrayOf(3.5f, 8.5f, 3f, 3f, 3f)

    /** A child's tolerance: the parents' average plus normal(0, sd), at most [TOLERANCE_CHANGE] from that average (spec 3.4). */
    const val TOLERANCE_CHILD_SD = 0.05f
    const val TOLERANCE_CHANGE = 0.2f
    const val OXYGEN_MIN = 3f

    /** Chance that a made name has three syllables instead of two (spec 4.1). */
    const val THREE_SYLLABLE_CHANCE = 0.5f
}
