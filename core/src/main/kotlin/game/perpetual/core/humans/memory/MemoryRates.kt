package game.perpetual.core.humans

import game.perpetual.core.contracts.EventKind
import kotlin.math.roundToInt

/** Tunables of memories and bonds (spec 4.10, 4.15). Numbers from the spec are fixed; the others are starting values. */
object MemoryRates {
    /**
     * Memories a soul keeps; the lightest go first. Row B8 of spec 15.3. Spec 4.15 says Perpetuals have no limit; the report
     * asks the overseer which one holds.
     */
    const val SOUL_MEMORIES = 1_000

    /** A memory of at least this weight does not fade (4.15). */
    const val FADE_EXEMPT_WEIGHT = 90f

    /** Fading a year is `FADE_BASE * (FADE_CENTRE - memory trait)` (4.15). */
    const val FADE_BASE = 3f
    const val FADE_CENTRE = 1.5f

    /** Most bonds one person keeps (4.10). */
    const val BONDS_MAX = 16

    /** Strength of a new family bond (4.10). */
    const val FAMILY_BOND = 60f

    /** A bond with a settlement mate grows by this times the average sociability of the two, each day (4.10). */
    const val DRIFT_PER_SOCIABILITY = 0.1f

    /** Chance a day that a person has a chance encounter with someone in their settlement (T). */
    const val ENCOUNTER_CHANCE = 0.1f

    /** Partners need a bond above this (4.10). */
    const val PARTNER_BOND = 40f

    /** Chance a day that an eligible pair become partners (4.10). */
    const val PARTNER_CHANCE = 0.01f

    /** A partnership ends when its bond falls below this (4.10). */
    const val QUARREL_BOND = -20f

    /** Partners are adults of this many years or more (4.10). */
    const val ADULT_YEARS = 18

    const val BOND_MIN = -100f
    const val BOND_MAX = 100f
}

/** The starting weight and feeling of a memory (4.15). */
internal data class MemoryStart(val weight: Float, val feeling: Int)

/**
 * The row of 4.15 for [kind], or null when the table gives no memory for it. The DEATH row is the witnessed one; a bonded person's
 * memory is [bondedDeathWeight] and [bondedDeathFeeling].
 */
internal fun memoryStart(kind: EventKind): MemoryStart? = when (kind) {
    EventKind.BIRTH -> MemoryStart(90f, 80)
    EventKind.DEATH -> MemoryStart(30f, -20)
    EventKind.REBIRTH -> MemoryStart(100f, 0)
    EventKind.INJURY -> MemoryStart(50f, -40)
    EventKind.DISCOVERY -> MemoryStart(95f, 70)
    EventKind.LESSON -> MemoryStart(25f, 10)
    EventKind.GIFT -> MemoryStart(90f, 60)
    EventKind.FIRST_SIGHT -> MemoryStart(35f, 20)
    EventKind.JOURNEY -> MemoryStart(30f, 10)
    EventKind.DISASTER -> MemoryStart(70f, -60)
    EventKind.RECORD_LOST, EventKind.KNOWLEDGE_LOST -> MemoryStart(40f, -30)
    EventKind.PARTNERED -> MemoryStart(70f, 60)
    else -> null
}

/** Weight of the memory of a bonded person's death: 50 + bond / 2, clamped to 0..100 (4.15). */
internal fun bondedDeathWeight(bond: Float): Float = (50f + bond / 2).coerceIn(0f, 100f)

/** Feeling of the memory of a bonded person's death: -bond, clamped to -100..100 (4.15). */
internal fun bondedDeathFeeling(bond: Float): Byte = (-bond).coerceIn(-100f, 100f).roundToInt().toByte()
