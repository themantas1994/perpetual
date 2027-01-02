package game.perpetual.core.humans

/** The tunable numbers of spec 4.3 and 4.11 to 4.13 that `LifecycleSystem` uses. */
object LifecycleRates {
    // Needs (4.3), per day
    const val HUNGER_RISE = 14f
    const val THIRST_RISE = 34f
    const val FATIGUE_RISE = 25f
    const val HEAVY_WORK_FATIGUE = 10f
    const val SLEEP = 35f
    const val COLD_PER_DEGREE = 15f
    const val COLD_FALL = 40f
    const val SOCIAL_RISE = 5f
    const val COMPANY = 15f

    // Harm at a need of 100 (4.3). Endurance softens hunger and fatigue (4.2)
    const val HUNGER_HARM = 3f
    const val THIRST_HARM = 30f
    const val FATIGUE_HARM = 2f
    const val COLD_HARM = 8f
    const val SOCIAL_HARM = 0.2f
    const val ENDURANCE_BASE = 1.3f
    const val ENDURANCE_GAIN = 0.6f

    // Warmth (4.3). Home warmth is by site type: hut, house, stone, concrete, tower
    val HOME_WARMTH = floatArrayOf(1f, 2f, 2.5f, 3f, 4f)
    const val HEARTH_WARMTH = 1.5f

    /** Tiles from a home within which one is at home (spec 16, D4). */
    const val AT_HOME = 5

    // Suffocation, heat and poison (4.12)
    const val SUFFOCATION_BASE = 10f
    const val SUFFOCATION_PER_POINT = 10f
    const val HEAT_PER_POINT = 6f
    const val HOME_COOLING = 0.5f
    const val CHILL_COOLING = 2f
    const val LAND_POISON = 1.5f
    const val AIR_POISON = 2f

    // Health, harm and clothing
    const val REGAIN = 1f
    const val REGAIN_PER_ENDURANCE = 2f
    const val REGAIN_NEED_LIMIT = 70f
    const val HARM_KEPT = 29f / 30f
    const val CLOTHING_WEAR = 3f / 730f

    // Accidents (4.12), per day
    const val ACCIDENT = 0.00001f
    const val MINING = 5f
    const val HUNTING = 4f
    const val BUILDING = 3f
    const val ORDERLY = 50f
    const val ORDERLY_FACTOR = 0.5f
    const val WOUND_SHARE = 0.75f
    const val WOUND_LEAST = 30f
    const val WOUND_RANGE = 50f

    // Old age (4.12)
    const val AGE_HAZARD = 0.00012
    const val AGE_GROWTH = 0.075
    const val CARE_PER_TREAT = 0.15f
    const val LEAST_CARE = 0.3f
    const val SLOW_AGEING = 0.5f

    // Birth (4.11)
    const val ADULT_YEARS = 18
    const val LAST_CHILD_YEARS = 45
    const val CONCEPTION = 0.004f
    const val FED_HUNGER = 80f
    const val HUNGER_SPAN = 50f
    const val BABY_YEARS = 2
    const val WITH_BABY = 0.1f
    const val BONDED = 40f
    const val TWINS = 0.012f
    const val PREGNANCY_DAYS = 270
    const val MOTHER_DEATH = 0.012f
    const val NEWBORN_DEATH = 0.04f
    const val TREAT_AT_BIRTH = 0.3f

    /** From this day of pregnancy a child can live though the mother dies. */
    const val VIABLE_DAYS = 240
    const val VIABLE_WITH_SURGEON = 0.5f
    const val VIABLE = 0.1f

    // Founders (2.11)
    const val FOUNDER_AGE_LEAST = 18
    const val FOUNDER_AGE_SPAN = 17
    const val FOUNDER_REACH = 3

    /** The warmth from which on heat takes more health than comes back to most people. */
    const val FOUNDER_WARMTH_MOST = 8.8f
    const val FOUNDER_OXYGEN_MIN = 3f
}
