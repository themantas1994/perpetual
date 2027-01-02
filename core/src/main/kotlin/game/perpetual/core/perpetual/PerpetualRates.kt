package game.perpetual.core.perpetual

import game.perpetual.core.contracts.Limits

/** The numbers of spec 7. All are rules of the spec, not tuning. */
object PerpetualRates {
    /** A pregnancy takes the soul of someone who dies only with more days than this left (7.2). */
    const val WOMB_DAYS_LEFT = 30

    /** The age from which a Perpetual dreams of an old home, and how many tiles away it may be (7.4). */
    const val DREAM_AGE = 12
    const val DREAM_REACH = 40

    /** Who loses the status over their maximum age gets from 1 day to this many more, up to [OLDEST_YEARS] (7.5). */
    const val EXTRA_DAYS_MOST = 5 * Limits.DAYS_PER_YEAR
    const val OLDEST_YEARS = Limits.MAX_AGE_HIGH
}
