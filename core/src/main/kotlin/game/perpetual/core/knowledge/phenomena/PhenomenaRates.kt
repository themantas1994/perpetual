package game.perpetual.core.knowledge

/** The tunable numbers of the phenomena that `DiscoverySystem` raises (spec 5.3). A chance is per day, for each tile or person. */
object PhenomenaRates {
    /** Each block's land is looked over every so many days, with the chance of all of them at once. It must divide 30. */
    const val LAND_EVERY = 10

    // Sky, warmth and wind
    const val NIGHT_SKY_CHANCE = 0.03f
    const val NIGHT_SKY_RAIN = 9f
    const val NIGHT_COOLING = 1f
    const val COLD_NIGHT = 4f
    const val FREEZING = 4.3f
    const val DROUGHT_MOISTURE = 15

    // Fire, on a tile or in a hearth
    const val COOKED_BIOMASS = 20
    const val HEARTH_COOKS_CHANCE = 0.02f
    const val FLASH_CHANCE = 0.01f
    const val ORE_CHANGED_CHANCE = 0.02f
    const val POWDER_CHANCE = 0.005f
    const val POWDER_RAIN = 2f
    const val POWDER_HARDNESS_LOW = 4f
    const val POWDER_HARDNESS_HIGH = 6f

    /** How far the fuel for a hearth is fetched from: the reach of a person on foot (4.5). */
    const val HEARTH_REACH = 5

    // Land and plants
    const val DRIED_CHANCE = 0.02f
    const val DRIED_BIOMASS = 20
    const val DRIED_MOISTURE = 25
    const val WARM = 6f
    const val BENT_CHANCE = 0.005f
    const val BENT_BIOMASS = 30
    const val FLOATING_CHANCE = 0.01f
    const val FLOATING_BIOMASS = 30
    const val ROLLING_TREES_CHANCE = 0.001f
    const val ROLLING_BIOMASS = 60
    const val FERMENTED_CHANCE = 0.002f
    const val FERMENTED_BIOMASS = 80
    const val COLOURED_RICHNESS = 2f
    const val CLAY_DRY_MOISTURE = 20
    const val TIRED_FATIGUE = 50
    const val SALT_MOISTURE = 50
    const val POLLUTED_TAINT = 10
    const val POLLUTED_AIR = 0.5f
    const val PEST_CHANCE = 0.002f
    const val PEST_FIELDS = 0.3f

    // Animals
    const val TRACKS_MOISTURE = 20
    const val RICH_BIOMASS = 70

    // Work
    const val SPARKS_CHANCE = 0.002f
    const val TANNED_CHANCE = 0.01f
    const val TANNED_RANGE = 2
    const val HEAVY_CHANCE = 0.02f
    const val ROLLING_WORK_CHANCE = 0.01f
    const val HOT_FURNACE_CHANCE = 0.05f
    const val PULP_CHANCE = 0.005f
    const val PULP_RANGE = 2
    const val LIGHT_WATER_CHANCE = 0.01f
    const val LIGHT_GLASS_CHANCE = 0.05f
    const val ASH_CHANCE = 0.005f
    const val STEAM_CHANCE = 0.01f
    const val STEAM_RANGE = 2
    const val LODESTONE_CHANCE = 0.01f
    const val SHAFT_CHANCE = 0.02f
    const val SHAFT_MOISTURE = 60
    const val SHAFT_RANGE = 3
    const val SAP_CHANCE = 0.01f
    const val SAP_RANGE = 1
    const val DARKENS_CHANCE = 0.01f
    const val MOULD_CHANCE = 0.003f

    /** Food lost to spoilage of which something is still to be seen in the store. */
    const val SPOILED_FOOD = 1f
    const val MILKERS_DAYS = 10

    // Smoke in a home
    const val SMOKE_CHANCE = 0.001f
    const val SMOKE_HARM = 10f

    /** Richness of a deposit that shows, and the units of a good that count as being in store (2.13). */
    const val RICH = 3f
    const val STORED = 1f
}
