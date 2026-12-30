package game.perpetual.core.humans

/** The numbers of disease (spec 4.13). Those marked (T) are tunable starting values. */
object DiseaseRates {
    /** New strains per member of a settlement per day, before the factor of the route (T). */
    const val NEW_STRAIN = 0.00001f

    /** CONTACT: the people in the home block over this (T). */
    const val CROWDING = 60f

    /** WATER: `1 + this x waterHarm`, and doubled where no member knows `drain` (T). */
    const val WATER_HARM = 5f
    const val NO_DRAIN = 2f

    /** How far from home the water that people drink is looked for, and the most salt that can be drunk (spec 4.3, 4.5). */
    const val WATER_RANGE = 5
    const val DRINKABLE_SALT = 3f

    /** ANIMAL: the tame animals of the settlement and the rats at home, over this (T). */
    const val ANIMALS = 20f
    const val RAT = 7
    const val RAT_RANGE = 2

    /** FOOD: the spoiled food per member over this, a month of one person's food (T). */
    const val SPOILED_PER_MEMBER = 30f

    /** What a new strain can be (T). Immunity is in years. */
    const val LEAST_SPREAD = 0.02f
    const val MOST_SPREAD = 0.4f
    const val LEAST_LETHALITY = 0.001f
    const val MOST_LETHALITY = 0.3f
    const val LEAST_DAYS = 5
    const val MOST_DAYS = 60
    const val LEAST_IMMUNITY_YEARS = 1
    const val MOST_IMMUNITY_YEARS = 100

    /** At most this many sick people of a block count against one person. */
    const val MOST_CONTACTS = 5

    /** `1 / (1 + this x E)` of PREVENT for transmission, and of TREAT for death. */
    const val PREVENTION = 0.15f
    const val TREATMENT = 0.3f

    /** Milkers catch ANIMAL strains this much as often. */
    const val MILKER = 0.5f

    /** Health lost a day while sick. */
    const val SICK_HARM = 1f

    /** Death: `lethality / days x (base - per x endurance)`, times [CHILD] under [CHILD_YEARS]. */
    const val DEATH_BASE = 1.3f
    const val DEATH_PER_ENDURANCE = 0.6f
    const val CHILD = 3f
    const val CHILD_YEARS = 5

    /** An epidemic is at least this many people and one in this many of a settlement. */
    const val EPIDEMIC_PEOPLE = 5
    const val EPIDEMIC_ONE_IN = 10

    /** Lung illness: air poison above [CLEAN_AIR] gives this chance a day per point above it, and takes [LUNG_HARM] health. */
    const val CLEAN_AIR = 1f
    const val LUNG_CHANCE = 0.001f
    const val LUNG_HARM = 10f
}
