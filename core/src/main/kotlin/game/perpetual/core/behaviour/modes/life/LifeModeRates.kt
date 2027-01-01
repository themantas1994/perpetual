package game.perpetual.core.behaviour

/**
 * The numbers of the modes from HARVEST_ANIMAL to FORESEE (spec 4.8). Those of the spec come first; those marked (T) are tunable
 * starting values that the spec leaves open. Times are in days, distances in tiles.
 */
object LifeModeRates {
    // HARVEST_ANIMAL
    const val HUNT_RANGE = 4
    const val FISH_RANGE = 3
    const val SUCCESS_PER_E = 0.12f
    const val MOST_SUCCESS = 0.9f
    const val FOOD_PER_SIZE = 8f
    const val UNBUTCHERED = 0.4f
    const val HIDE_PER_SIZE = 0.5f
    const val INJURY_CHANCE = 0.02f
    const val INJURY_TEMPER = 5f

    /** Health and wound of a hunting injury for each point of size, and the most (T). */
    const val INJURY_PER_SIZE = 8f
    const val WORST_INJURY = 60f

    // FARM
    const val NORTH_WINDOW = 240
    const val SOUTH_WINDOW = 58
    const val WINDOW_DAYS = 30
    const val FIELDS_PER_E = 2f
    const val HARVEST_FROM = 30
    const val FULL_TENDING = 180
    const val YIELD_PER_GROWTH = 365f * 3f
    const val YIELD_BASE = 0.6f
    const val YIELD_PER_LEVEL = 0.1f
    const val HARVEST_TIRES = 25
    const val FERTILISE = 20
    const val SEEDS_PER_E = 1.2f
    const val WARNED_MOISTURE = 50

    /** Fields a settlement lays out for each member (T), and how near home they begin (T). */
    const val FIELDS_PER_MEMBER = 1f
    const val FIELD_FROM = 2

    // Plants as a source of food, wood and fibre
    const val EDIBLE_PLANT = 3f
    const val TIMBER_PLANT = 5f
    const val BIOMASS_PER_UNIT = 2f

    /** Biomass left standing, so that it grows again (T). */
    const val STUBBLE = 5
    const val GATHER_RANGE = 3

    // HERD
    const val ANIMALS_PER_E = 15f
    const val HERD_FOOD_PER_SIZE = 0.15f
    const val TAMABLE_TEMPER = 3f
    const val TAME_RANGE = 4

    // PREPARE and PRESERVE
    const val MEALS_PER_E = 10f
    const val MEAL_GAIN = 0.2f
    const val COOKED_GAIN = 0.3f
    const val PRESERVED_PER_E = 20f
    const val SPOILAGE = 0.08f

    /** What a store or a hospital adds to the work done there (spec 4.9). */
    const val SITE_BONUS = 1.2f

    // CARRY and TRADE
    const val CARRIED_PER_E = 10f
    const val WATER_PEOPLE_PER_E = 10f
    const val WATER_FAR_BASE = 5f
    const val WATER_FAR_PER_E = 2f

    /**
     * Units of each good that a settlement wants for each member (T), in the order of `Good`. Carriers bring what is furthest below
     * it, and traders measure the days that a good lasts by it.
     */
    val WANTED = floatArrayOf(
        10f, 1f, 2f, 1f, 2f, 2f, 1f, 0.5f,
        0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f,
        1f, 0.2f,
    )

    /** Of what is fetched from further off than a day's walk: the tiles around the one found that are taken from with it. */
    const val FAR_AROUND = 3

    /** The most tiles that one search of the whole reach looks at (T). */
    const val FAR_TRIES = 8

    // TRACK
    const val TRACKING_PER_E = 0.05f

    /** A tracking bonus above this is not worth working for (T). */
    const val MOST_TRACKING = 1f

    /** At most one tracker a day for each of so many members, and at least one (T). */
    const val PEOPLE_PER_TRACKER = 20

    // TRADE
    const val TRADE_REACH = 3

    /** The most that a ledger adds to what is swapped (spec 4.8, LEDGER). */
    const val MOST_LEDGER = 0.5f
    const val SWAP_PER_E = 5f
    const val TRADE_TRUST = 2f

    /** Days of food under which a settlement lacks food, and the smallest swap worth making (T). */
    const val LACKS_FOOD_DAYS = 5f
    const val LEAST_SWAP = 1f

    /** The imitation chance of spec 5.7. */
    const val IMITATION = 0.05f
    const val IMITATION_MEMORY = 0.5f

    // SUPPLY_WATER
    const val WELL_DAYS = 10f
    const val CHANNEL_DAYS = 3f
    const val PEOPLE_PER_WATER_LEVEL = 200
    const val WELL_MOISTURE = 20
    const val DRINK_RANGE = 5

    /** The most salt and poison of water that is drunk (spec 2.13). */
    const val FRESH_SALT = 3f
    const val FRESH_POISON = 2f

    // CLEAN_WATER
    const val CLEANED_PER_E = 100f

    // FIRE
    const val HEARTH_WOOD = 0.2f
    const val CARRY_FIRE_RANGE = 20
    const val LIGHT_GAIN = 0.1f

    // INSULATE
    const val CLOTHED_PER_E = 3f
    const val WARMTH_FACTOR = 0.8
    const val WARMTH_POWER = 0.6
    const val MOST_WARMTH = 3f
    const val CLOTH_PER_PERSON = 2f

    /** Clothes are made anew when this share of their warmth is left (T). */
    const val WORN_SHARE = 0.5f

    // BUILD_HOME and BUILD_AID, homes from hut to tower
    val HOME_DAYS = floatArrayOf(10f, 40f, 120f, 80f, 400f)
    val HOME_BEDS = intArrayOf(6, 10, 12, 30, 200)
    const val MATERIAL_PER_BED = 2f
    const val AID_PER_E = 0.2f

    // HABITAT
    const val SENT_PER_E = 10f
    const val DAYS_AWAY = 100

    /** Of a settlement at most this share is off the world, and food for this many days is in store for each who goes (T). */
    const val MOST_AWAY = 0.5f
    const val FOOD_DAYS_AWAY = 10
    const val AWAY_FOOD = 3f

    // RESHAPE
    const val RESHAPE_DAYS = 200f
    const val RESHAPE_RANGE = 20
    const val LOAM = 0

    // TREAT
    const val HEAL_PER_E = 4f
    const val WOUND_PER_E = 10f
    const val MEDICINE_USED = 0.2f
    const val OPERATION_RISK = 0.1f
    const val OPERATION_HARM = 20f
    const val HEALING_BOND = 10f

    /** How much an illness counts beside lost health and wounds when the next patient is chosen (T). */
    const val SICK_URGENCY = 20f

    // PREVENT
    const val VACCINATED_PER_E = 5f

    // MIDWIFE: how long before a birth a midwife is with the mother (T)
    const val MIDWIFE_DAYS = 30

    // CLEAN_AIR
    const val AIR_PER_E = 0.00005f

    // SLOW_AGEING
    const val SLOWED_PER_E = 5f
    const val SLOWED_DAYS = 365
    const val SLOWED_FROM_YEARS = 18

    // GUARD and ORDER
    const val WALL_RANGE = 5
    const val MOST_ORDER = 100f

    // FORESEE
    const val HARVEST_KNOWN_GAIN = 0.1f
    const val DRY_HOME = 20
    const val STORM_RADIUS = 6

    /** How far from home sites are built and looked for, and the furthest that goods are fetched in a day (T). */
    const val TOWN_RANGE = 10
    const val FETCH_RANGE = 10
}
