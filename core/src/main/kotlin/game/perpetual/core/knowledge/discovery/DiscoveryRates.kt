package game.perpetual.core.knowledge

/** The tunable numbers of exposures and discovery (spec 5.4 to 5.6). */
object DiscoveryRates {
    /** Each person is checked once in so many ticks. */
    const val CHECK_EVERY = 30

    /** From this age, in years, a person is checked. */
    const val CHECKED_FROM = 2

    /** How near home a person counts as being at home for what is within reach (5.5). */
    const val HOME_RANGE = 5

    /** How far a person sees the land (5.2). */
    const val SEEING_RANGE = 3

    // Chance of a discovery (5.6)
    const val CURIOSITY_BASE = 0.5f
    const val NEED_GAIN = 0.5f
    const val STUDY_GAIN = 0.5f
    const val STUDY_DAYS = 50f
    const val MOST_STUDY = 4f
    const val STUDY_FADE = 1f / 365
    const val SKILL_GAIN = 200f
    const val FIRST_SKILL = 10

    // Experiences (5.4)
    const val GROUP_OTHERS = 3
    const val CROWD = 60
    const val STORE_DAYS = 5f
    const val DEBTOR_AGE = 6

    /** Food eaten in a day by a child of 0, and more for each year, until the age of an adult's portion (4.3). */
    const val CHILD_FOOD = 0.4f
    const val CHILD_FOOD_PER_YEAR = 0.05f
    const val CHILD_EATS_UNTIL = 12
}
