package game.perpetual.core.world

/** The tunable numbers of world generation (spec 2.11). Ids are those of `materials.json`. */
internal object GenerationRates {
    val SIDES = listOf(128, 192, 256)
    const val MAX_RICHNESS = 3f
    const val MAX_LATITUDE = 4f

    // Height
    const val OCTAVES = 5
    const val HEIGHT_WAVES = 3f
    const val BORDER_DROP = 0.35f

    // Water
    const val SEA_AT_LEAST = 200
    const val SIDE_PER_RIVER = 16
    const val SOURCE_SHARE = 0.15f
    const val SOURCE_SPACING = 12
    const val STUCK_STEPS = 30

    // Land
    const val MOUNTAIN_ABOVE = 0.85f
    const val HILL_ABOVE = 0.7f
    const val BASALT_ABOVE = 0.6f
    const val GRAVEL_ABOVE = 0.5f
    const val SEA_SHORE = 1
    const val FRESH_SHORE = 2
    const val CLAY_SHARE = 0.3f
    const val BLACK_SOIL_SHARE = 0.4f
    const val PEAT_ABOVE = 0.8f
    const val SAND_BELOW = 0.2f
    const val NEAR_WATER_REACH = 10
    const val NEAR_WATER_WETNESS = 0.2f
    const val WETNESS_WAVES = 6f
    const val ROCK_KIND_WAVES = 8f

    // Special rock
    const val ROCK_REFERENCE_SIDE = 192f
    const val PATCH_RADIUS_MAX = 4
    const val HIGH_ABOVE = 0.5f
    const val PREFERENCE = 0.9f

    /** Mean number of patches at side 192 and richness 1, for the materials from [FIRST_SPECIAL] on. */
    val PATCHES = floatArrayOf(6f, 2f, 4f, 2f, 3f, 2f, 5f, 3f, 1.5f, 2f, 2f, 4f, 3f, 2f, 1f)
    const val FIRST_SPECIAL = 9

    /** Bog iron, saltpetre earth, oil sand and bauxite earth lie low; the other special rocks lie high. */
    val LOWLAND = intArrayOf(16, 19, 21, 22)
}
