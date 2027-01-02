package game.perpetual.core.behaviour

/** The tunable numbers of choosing, moving, eating and drinking (spec 4.3 to 4.9). Times are in days, distances in tiles. */
object BehaviourRates {
    // Choosing (4.5)
    const val PLAN_EVERY = 3
    const val PRESSING = 70f

    /** Thirst rises by 34 a day and harms at 100, so people must see to it a day before that. */
    const val PRESSING_THIRST = 66f
    const val NOISE = 5f
    const val TRADE_GAIN = 200f
    const val NIGHT_COOLING = 1f
    const val COLD_NIGHT = 4f
    const val COLD_NIGHT_NEED = 20f
    const val WATER_RANGE = 5
    const val NO_WATER_NEED = 60f

    /** What a well, a channel or clean water is worth to those who know how, though there is fresh water (B3). */
    const val WATER_WORKS_NEED = 10f
    const val HOMELESS_NEED = 60f

    /** The need for shelter of someone without a home who is by their own people already and knows no better. */
    const val SHELTERED_NEED = 15f
    const val FOOD_DAYS_NEED = 10f

    /** With less food in store than for so many days, only the food of the same day counts (4.5). */
    const val SAFE_FOOD_DAYS = 3f

    /** With more, this share of the plans for food is for the practice of what people know. */
    const val PRACTICE = 0.2f
    const val DANGER_NEED = 90f
    const val DANGER_RANGE = 3
    const val HUNGRY_ANIMAL = 40f
    const val DANGEROUS_SIZE = 4f
    const val STARVING = 60f
    const val STARVING_TRAVEL_NEED = 40f
    const val CURIOUS_TRAVEL_NEED = 15f
    const val DREAM_GAIN = 20f
    const val DREAM_AGE = 12
    const val DREAM_RANGE = 40
    const val FEW_TOOLS_NEED = 50f
    const val MAKE_NEED = 25f
    const val RECORD_NEED = 20f
    const val SCRIBES_NEED = 10f
    const val TEACH_NEED = 30f
    const val PUPIL_RANGE = 3
    const val STUDY_NEED = 40f
    const val POWER_NEED = 40f

    /** More pupils than this do not make a person want to teach more. It also bounds the search for them. */
    const val MOST_PUPILS = 4

    /** People near a teacher who are looked at to find those pupils. */
    const val PUPILS_LOOKED_AT = 12

    /** Below this health a member of the settlement counts as a patient. */
    const val PATIENT_HEALTH = 90f

    /** Memories of a tile that keep people away, and that draw them (4.15). */
    const val BAD_PLACE = -100f
    const val GOOD_PLACE = 100f

    // Reach (4.5, 5.5)
    const val REACH_ON_FOOT = 5
    const val REACH_WHEEL = 10
    const val REACH_SHIP = 25
    const val REACH_RAILWAY = 60

    /** How near home a person counts as being at home for what is within reach. */
    const val HOME_RANGE = 5

    /** How far from the home tile the homes and walls of a settlement stand. */
    const val TOWN_RANGE = 10

    // Effect (4.6, 4.7)
    const val TRAIT_BASE = 0.7f
    const val TRAIT_GAIN = 0.6f
    const val BETTER_GAIN = 0.25f
    const val MOST_BETTER = 8
    const val TOOL_GAIN = 0.1f
    const val MACHINE_GAIN = 0.1f
    const val WORK_AGE = 6
    const val ADULT_AGE = 18
    const val PRIME_AGE_END = 40
    const val OLD_AGE = 90
    const val OLD_STRENGTH = 0.5f
    const val OLDEST_AGE = 110
    const val OLDEST_STRENGTH = 0.3f

    /** A Perpetual's body stays at this age (7.1). */
    const val PERPETUAL_AGE = 30
    const val WORN_OUT = 100f
    const val TIRED_OUTPUT = 0.5f
    const val SICK_OUTPUT = 0.5f

    /** Condition that a day of `make` or `shelter` work gives back to the home or wall that needs it most (4.8). */
    const val REPAIR = 5f

    /** On the way home hunger below this is no reason to stop: a day later it would begin to harm. */
    const val STOP_TO_EAT = 86f

    // Moving (4.5)
    const val TILES_A_DAY = 4f
    const val HARD_GROUND = 7f
    const val HARD_GROUND_COST = 2f
    const val ROAD_COST = 0.5f
    const val DETOUR = 24

    /** Searches of that length one after the other before a way home, or to a new home, counts as too winding. */
    const val DETOURS = 8

    /** The days that a band may need to a new home. */
    const val LONGEST_MOVE = 40

    /** The detour that someone with a map finds. */
    const val DETOUR_WITH_MAP = 48
    const val SWIM_RANGE = 3
    const val JOURNEY = 20

    /** Days on the way that a person plans a journey for, and the tiles they try before they stay. */
    const val JOURNEY_DAYS = 5
    const val JOURNEY_TRIES = 4
    const val MAP_RANGE_GAIN = 1.5f

    /** Chance of leaving for good, at each plan that finds no way home, and how much likelier it is for the lonely. */
    const val CUT_OFF_LEAVES = 0.3f
    const val LONELY_LEAVES = 3f
    const val LONELY = 100f

    /** How far people look for water, for food when they are hungry, and for shelter. */
    const val WATER_SEARCH = 60
    const val FOOD_SEARCH = 40
    const val SHELTER_SEARCH = 5
    const val CHILD_YEARS = 5
    const val CARRIED_YEARS = 2
    const val CHILD_FOLLOWS = 2

    // Eating (4.3)
    const val HUNGER_PER_FOOD = 14f
    const val MOST_FOOD = 3f
    const val CHILD_EATS_UNTIL = 12
    const val CHILD_FOOD = 0.4f
    const val CHILD_FOOD_PER_YEAR = 0.05f
    const val FORAGED = 1.5f
    const val FORAGE_BIOMASS = 50f
    const val FORAGE_EDIBLE = 5f
    const val FORAGE_RANGE = 3
    const val BIOMASS_PER_FOOD = 2f

    /** Biomass of each plant that foragers leave on a tile, so that it grows again. */
    const val LEFT_STANDING = 4

    /** Food a grown finder takes from a carcass in a day. */
    const val CARRION_A_DAY = 5f

    /** Less than this in a day is not worth foraging for. */
    const val LEAST_FORAGED = 0.1f

    /** Food in a day that makes a place worth staying at, and how many people are sent to one tile. */
    const val GOOD_FORAGE = 1.5f
    const val FORAGERS_A_TILE = 6
    const val NURSING_FOOD = 0.3f

    /** The daily chance that an infant dies who is not fed by its mother: half of them live through a year. */
    const val ORPHAN_DEATH = 0.0018972f
    const val AWAY_FOOD = 3f
    const val FAMINE_BOND = 8f

    // Drinking (4.3, 2.3)
    const val DRINKABLE_SALT = 3f
    const val SALT_THIRST = 10f
    const val WATER_HARM = 20f

    /** Health taken by what kills at once. */
    const val SUDDEN_DEATH = 1000f
}
