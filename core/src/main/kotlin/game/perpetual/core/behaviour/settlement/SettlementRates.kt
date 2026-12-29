package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits

/** The tunable numbers of settlements (spec 4.4, 4.8, 4.16, 5.3). Times are in days, distances in tiles. */
object SettlementRates {
    // Founding, joining, splitting and moving (4.4)
    const val FOUND_RANGE = 5
    const val FOUNDERS = 3
    const val JOIN_RANGE = 15
    const val SIZE = 60
    const val SIZE_TALK = 150
    const val SIZE_VILLAGE = 600
    const val SIZE_LAW = 2_000
    const val SIZE_DRAINS = 10_000

    /** One in so many adults must be able to talk for [SIZE_TALK]. */
    const val TALKERS = 3
    const val HUNGRY = 60f
    const val HUNGRY_DAYS = 60
    const val LEAST_LEAVE = 0.2f
    const val MOST_LEAVE = 0.4f
    const val NEAREST_SITE = 8
    const val FURTHEST_SITE = 40
    const val NOMADS_LEAVE = 0.3f

    /**
     * With food for fewer days than this, people without a site leave sooner: when the plants are below this share of their average,
     * or hunger is above this. At 30 in 100 a day of foraging feeds nobody any more, and a band that waited for that would starve.
     */
    const val NOMADS_FOOD_DAYS = 3
    const val NOMADS_LEAVE_EMPTY = 0.6f
    const val NOMADS_HUNGER = 28f

    /** Each settlement measures the plants around it, and thinks of moving, once in so many days. */
    const val LOOK_EVERY = 10

    /** Each settlement that is too large or too hungry tries to split once in so many days. */
    const val SPLIT_EVERY = 30

    /** Searches for a new place in one day, over all settlements. The others wait for their next turn. */
    const val SEARCHES_A_DAY = 4

    /** Tiles without water near them that people cross on foot before thirst harms them, and as many as most of them survive. */
    const val DRY_TILES = 6
    const val MOST_DRY_TILES = 12

    /** After so many days of hunger people leave for any place where they can live, however little better it is. */
    const val DESPERATE_DAYS = 10

    // Language (4.16)
    const val LANGUAGE_DAYS = 5 * Limits.DAYS_PER_YEAR
    const val LANGUAGE_EVERY = 30

    // What makes a good place
    const val SITE_STEP = 4
    const val SITES_TRIED = 8

    /** So many places at most are looked at, those that nobody can walk to included. */
    const val WAYS_TRIED = 40
    const val WOOD_GAIN = 0.2f
    const val STONE_GAIN = 0.2f
    const val FAR_LOSS = 0.6f
    const val COLD_LOSS = 0.1f
    const val POISON_LIMIT = 2f
    const val WARM_FROM = 3.5f
    const val WARM_TO = 8.5f

    /** How far a home that is under water may be from the land it goes to. */
    const val RETREAT = 10

    // The store (4.4, 4.8)
    const val SPOILAGE = 0.08f
    const val SPOILED_FADE = 1f / 30
    const val SPOILED_SEEN = 1f
    const val FERMENT_DAYS = 5
    const val FERMENT_WARMTH = 6f
    const val FERMENT_CHANCE = 0.01f
    const val TOOL_WEAR = 0.002f
    const val TOOL_LEVEL = 4f
    const val MOST_TOOL_LEVEL = 10f
    const val HEARTH_WOOD = 0.2f

    // Fields (4.8): days of the year
    const val NORTH_WINDOW = 240
    const val SOUTH_WINDOW = 58
    const val WINDOW_DAYS = 30
    const val REST = 20

    // Homes and walls (4.8, 4.9)
    const val DECAY = 0.02f
    const val ACID_DECAY = 3f
    const val HARMLESS_ACID = 3f
    const val BEDS_HUT = 6
    const val BEDS_HOUSE = 10
    const val BEDS_STONE_HOUSE = 12
    const val BEDS_CONCRETE_HOUSE = 30
    const val BEDS_TOWER = 200

    /** People look for a better home once in so many days. */
    const val MOVE_HOUSE_EVERY = 30
}
