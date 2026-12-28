package game.perpetual.app.map

/**
 * Where each picture is in the atlas: 64 x 64 cells of 16 x 16 pixels, numbered by row. README.md in this folder has the same as a
 * table, for whoever draws the art.
 */
internal object AtlasLayout {
    /** Pixels along one side of a cell. */
    const val CELL = 16
    const val COLUMNS = 64
    const val SIZE = CELL * COLUMNS

    const val FLOOD = COLUMNS
    const val FIRE = COLUMNS + 1

    /** Only its first 8 x 8 pixels: a grey pattern for the ground, where 128 leaves the colour as it is. */
    const val DETAIL = COLUMNS + 2
    const val DETAIL_SIZE = 8

    /** The smallest copy of the picture is 2 x 2 pixels a cell. */
    const val LEVELS = 3

    /** [type] is the ordinal of a `SiteType`. */
    fun site(type: Int): Int = type

    fun animal(species: Int): Int = 2 * COLUMNS + species

    fun animalDot(species: Int): Int = 3 * COLUMNS + species

    /** [flags] as in `Snapshot.humanFlags`. */
    fun person(flags: Int): Int = 4 * COLUMNS + (flags and 15)

    fun personDot(flags: Int): Int = 5 * COLUMNS + (flags and 15)

    /** Which copy to use for tiles of [scale] pixels: the smallest that still has a pixel for each of them. */
    fun level(scale: Float): Int {
        var level = 0
        while (level < LEVELS && CELL shr (level + 1) >= scale) level++
        return level
    }
}

/** How creatures are drawn, by the size of a tile (spec 9.5). */
internal enum class Detail {
    SPRITES,
    DOTS,

    /** No creatures, but a colour on the tiles where they are. */
    TINT,
    ;

    companion object {
        /** For tiles of [scale] pixels. */
        fun at(scale: Float): Detail = when {
            scale >= 6f -> SPRITES
            scale >= 3f -> DOTS
            else -> TINT
        }
    }
}
