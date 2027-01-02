package game.perpetual.core.knowledge

/** The tunable numbers of teaching, skill, records and loss (spec 5.7 to 5.11). Those marked (T) are not in the spec. */
object KnowledgeRates {
    /** The skill of a node that was taught, read, copied or given. */
    const val NEW_SKILL = 5
    const val MOST_SKILL = 100

    // Lessons (5.7): LESSON_CHANCE x TIER x (0.5 + skill/100) x (0.5 + pupil memory) x understanding
    const val LESSON_CHANCE = 0.05f
    const val SKILL_BASE = 0.5f
    const val MEMORY_BASE = 0.5f
    const val LESSON_BOND = 5f

    /** `TIER` of spec 4.6, by the tier of the teaching action. */
    val TIER = floatArrayOf(1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4.5f, 6f, 8f, 10f)

    // Understanding (4.16)
    const val ONE_ROOT_YEARS = 800f
    const val LEAST_UNDERSTANDING = 0.2f
    const val READING_UNDERSTANDING = 0.5f

    // Imitation (5.7), a chance each check
    const val IMITATION_CHANCE = 0.05f

    /** Added to the factor of the practitioners for each one after the first (T), up to [MOST_PRACTITIONERS]. */
    const val PER_PRACTITIONER = 0.25f
    const val MOST_PRACTITIONERS = 2f

    // Reading (5.7)
    const val READ_PER_DAY = 0.01f
    const val READING_RANGE = 3

    // Skill (5.8)
    const val PRACTICE_GAIN = 0.5f
    const val FADE = 0.3f
    const val FADE_CENTRE = 1.5f
    const val FADE_FLOOR = 5

    /** A node has gone unused for a year after so many 30-day units. */
    const val UNUSED_UNITS = 13

    // Records (5.10)

    /** Wear a year, by [game.perpetual.core.contracts.RecordMaterial]. */
    val WEAR_A_YEAR = floatArrayOf(0.2f, 0.05f, 1f, 0.8f, 0.8f, 5f)
    const val FIRE_WEAR = 50f

    /** What a day of fire takes from clay and stone. */
    const val HARD_FIRE_WEAR = 5f

    /** What a flood takes, once. */
    const val FLOOD_WEAR = 30f
    const val ACID_WEAR = 0.05f
    const val WARNED_SHARE = 0.5f
    const val WARNED_RANGE = 5
    const val LIBRARY_SHARE = 0.3f

    /** How near a digital record must have power to count as readable for the knowledge that is held (T): reach on foot. */
    const val POWER_REACH = 5
}
