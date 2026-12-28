package game.perpetual.core.world

/** The tunable numbers of the world (spec 2). A tile's values run from 0 to 100 and a property from 0 to 10, as in spec 2.1 to 2.4. */
object WorldRates {
    // Materials and deposits (2.2)
    const val FUEL_PER_COAL_OR_OIL = 0.5f
    const val POISON_PER_URANIUM = 0.3f
    const val POISON_PER_LEAD = 0.2f

    // Water (2.3)
    const val HARM_PER_POISON = 0.08f
    const val HARM_PER_ACID = 0.05f
    const val HARM_PER_SALT = 0.04f
    const val HARMLESS_ACID = 3f
    const val HARMLESS_SALT = 3f
    const val SALT_WATER = 6f

    /** Condition a stone or metal site loses a day, for each point of acid in the water beside it. */
    const val ACID_WEAR = 0.05f

    // Air (2.4)
    const val AIR_DRIFT = 0.0001f
    const val LEAST_CARBON_DIOXIDE = 0.5f
    const val CARBON_BASE = 0.4f
    const val CARBON_GAIN = 0.15f
    const val CARBON_CAP = 1.6f
    const val GREENHOUSE_ABOVE = 5f
    const val GREENHOUSE = 0.3f
    const val SEASON_SWING = 1.5f

    /** The day of the year on which the season passes 0 on the way to summer in the north. */
    const val SPRING_DAY = 80

    // Moisture and drought (2.6)
    const val MOISTURE_EVERY = 10
    const val MOISTURE_STEP = 15f
    const val MOISTURE_PER_RAIN = 9f
    const val MOISTURE_NEAR_WATER = 30f
    const val WATER_NEARBY = 3
    const val MOISTURE_CHANNEL = 25f
    const val DRYING_PER_WARMTH = 8f
    const val DRYING_ABOVE = 7f
    const val DROUGHT_CHANCE = 0.04f
    const val DROUGHT_CHANCE_PER_DRY = 0.04f
    const val DROUGHT_RAIN = 5f
    const val DROUGHT_DAYS = 120
    const val DROUGHT_FACTOR = 0.4f

    // Flood (2.6)
    const val FLOOD_CHANCE = 0.0015f
    const val FLOOD_RAIN = 4f
    const val FLOOD_RAIN_POWER = 1.5
    const val FLOOD_DAYS = 5
    const val FLOOD_STRETCH = 20
    const val FLOOD_REACH = 1
    const val WIDE_FLOOD_REACH = 2
    const val WIDE_FLOOD_RAIN = 8f
    const val FLOOD_FATIGUE = 20
    const val FLOOD_SITE_DAMAGE = 20
    const val DROWN_CHANCE = 0.005f
    const val WARNED_RANGE = 5
    const val WARNED_SHARE = 0.5f

    // Storms and wind (2.7, and the STORM of 8.2)
    const val STORM_CHANCE_PER_RAIN = 0.01f
    const val STORM_RADIUS = 6
    const val STORM_PUTS_OUT = 0.5f
    const val WIND_CHANCE = 0.1f
    const val WIND_CHANCE_PER_RAIN = 0.01f
    const val LIGHTNING_MOISTURE = 60
    const val GREAT_STORM_STRIKES = 3
    const val GREAT_STORM_MOISTURE = 30
    const val GREAT_STORM_SITE_DAMAGE = 10

    // Fire (2.8)
    const val BURNING_FUEL = 1f
    const val FUEL_PER_DAY_OF_FIRE = 2f
    const val MAX_FIRE_DAYS = 10
    const val SPREAD_CHANCE = 0.08f
    const val SPREAD_FUEL = 5f
    const val SPREAD_OXYGEN_FROM = 4f
    const val SPREAD_OXYGEN = 3f
    const val WIND_SPREAD = 2f
    const val MAX_SPREAD_CHANCE = 0.6f
    const val BURNT_PLANTS = 0.4f
    const val FIRE_SITE_DAMAGE = 25
    const val FIRE_HARM = 25f
    const val ASH_TAINT = 0.05f
    const val ASH_FATIGUE = 10

    // Signs from hearths and work (5.3)
    const val HEARTH_CHAR_CHANCE = 0.01f
    const val FIRED_SAND_CHANCE = 0.01f
    const val STATIC_SPARK_CHANCE = 0.005f
    const val STATIC_MOISTURE = 30

    /** How near home a person counts as being at home for what is within reach (5.5). */
    const val HOME_RANGE = 5

    /** Health taken by what kills at once. */
    const val SUDDEN_DEATH = 1000f

    // Plant growth (2.9)
    const val GROWTH_WET = 50f
    const val GROWTH_TIRED = 0.7f
    const val SALT_SHORE_GROWTH = 0.5f
    const val MAX_GROWTH = 1.6f

    // Taint (2.10)
    const val TAINT_FADE = 0.01f
    const val TAINT_EVERY = 30

    // Resource tags (2.13)
    const val REBUILD_EVERY = 30

    /** Tiles around a paint stroke whose supply is looked at again at once. */
    const val REPAINT_REACH = 10
    const val HOT_FUEL = 5f
    const val ORE_RICHNESS = 3f
    const val URANIUM_RICHNESS = 1f
    const val STONE_HARDNESS = 5f
    const val SHARP_HARDNESS = 6f
    const val SHARP_EDGE = 6f
    const val CLAY_HARDNESS_LOW = 2f
    const val CLAY_HARDNESS_HIGH = 3f
    const val CLAY_FERTILITY_LOW = 3f
    const val CLAY_FERTILITY_HIGH = 6f
    const val SAND_HARDNESS = 2f
    const val SAND_FERTILITY = 2f
    const val SOIL_FERTILITY = 4f
    const val SOIL_POISON = 5f
    const val FRESH_SALT = 3f
    const val FRESH_POISON = 2f
    const val WELL_MOISTURE = 10
    const val FISH_NOURISHMENT = 3f
    const val FISH_ACID = 3f
    const val RIVER_RAIN = 3f
    const val WOOD_VALUE = 5f
    const val FIBRE_VALUE = 5f
    const val EDIBLE_VALUE = 3f
    const val SAP_VALUE = 5f
    const val TAG_BIOMASS = 20
    const val BIG_SIZE = 5f
    const val TAME_TEMPER = 3f
    const val STORED = 1f
}
