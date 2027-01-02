package game.perpetual.core.god

/** The numbers of spec 7.5 and 8. All are rules of the spec, not tuning. */
internal object GodRates {
    const val OLDEST_PLACED = 100f

    /** The age of a Perpetual that the player places (7.5). */
    const val PERPETUAL_AGE = 20f

    const val LEAST_RADIUS = 1
    const val MOST_RADIUS = 20
    const val STORM_DAYS = 3

    /** A flood of the player's reaches land this many tiles from water (8.2). */
    const val FLOOD_FROM_WATER = 3
    const val MOST_INFECTED = 5
}
