package game.perpetual.core.contracts

/** Days since the world began. */
typealias Tick = Int

/** `y * side + x`. */
typealias TileIndex = Int

/** The hard limits of spec 1.6. */
object Limits {
    /** Living and unborn people together. */
    const val MAX_HUMANS = 10_000
    const val TAPER_FROM = 8_000
    const val MAX_ANIMALS = 20_000
    const val DAYS_PER_YEAR = 365
    const val MAX_AGE_LOW = 108f
    const val MAX_AGE_HIGH = 132f
    const val ORDINARY_MEMORIES = 100
    const val MAX_MATERIALS = 200
    const val MAX_WATER_BODIES = 200
    const val MAX_PLANT_SPECIES = 24
    const val MAX_ANIMAL_SPECIES = 40
    const val MAX_SETTLEMENTS = 512
    const val MAX_RECORDS = 4_000

    /** Tiles along one side of a block. */
    const val BLOCK = 8
    const val BREATHE_OXYGEN = 3f
    const val FIRE_OXYGEN = 5f
}
