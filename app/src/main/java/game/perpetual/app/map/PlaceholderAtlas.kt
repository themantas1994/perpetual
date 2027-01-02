package game.perpetual.app.map

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SiteType
import kotlin.math.abs

/**
 * Plain pictures for everything on the map, as 0xAARRGGBB, row by row. They are used until `assets/sprites/atlas.png` exists
 * (assignment C6).
 */
internal fun placeholderAtlas(): IntArray = PlaceholderAtlas().pixels

private const val INK = 0xFF1B1E23.toInt()
private const val PAPER = 0xFFF4F1E8.toInt()
private const val WOOD = 0xFF9A6A3C.toInt()
private const val ROCK = 0xFFA5A8AD.toInt()
private const val GOLD = 0xFFF0C419.toInt()
private const val WATER = 0xFF2F7FC1.toInt()
private const val FLAME = 0xFFE8590C.toInt()

/** Drawn as 8 x 8 blocks of 2 x 2 pixels: `#` is the colour, `+` the second colour, `o` ink, a full stop is clear. */
private class PlaceholderAtlas {
    val pixels = IntArray(AtlasLayout.SIZE * AtlasLayout.SIZE)

    init {
        sites()
        draw(AtlasLayout.FLOOD, List(4) { listOf("####....", "....####") }.flatten(), WATER)
        draw(
            AtlasLayout.FIRE,
            listOf("...#....", "...##...", "..###.#.", ".####.#.", ".##+###.", ".#+++##.", ".#+++##.", "..#+##.."),
            FLAME,
            GOLD,
        )
        ground()
        repeat(Limits.MAX_ANIMAL_SPECIES) {
            // Steps of 137 degrees around the colour circle, so that neighbours look different
            val colour = colour(hue = it * 137 % 360)
            draw(AtlasLayout.animal(it), shapeOf(it), colour, outline = true)
            draw(AtlasLayout.animalDot(it), SQUARE, colour, outline = true)
        }
        repeat(16) {
            person(it)
            personDot(it)
        }
    }

    private fun sites() {
        val home = listOf("...##...", "..####..", ".######.", "########", ".++++++.", ".++oo++.", ".++oo++.", ".++oo++.")
        val works = listOf("#.......", "#.#.....", "#.#.....", "########", "++++++++", "+o++o++o", "++++++++", "++++++++")
        for (type in SiteType.entries) {
            val cell = AtlasLayout.site(type.ordinal)
            when (type) {
                SiteType.NONE -> Unit

                SiteType.HUT -> draw(
                    cell,
                    listOf("........", "...##...", "..####..", "..####..", ".######.", ".##oo##.", "###oo###", "........"),
                    WOOD,
                )

                SiteType.HOUSE -> draw(cell, home, 0xFFB5452C.toInt(), WOOD)

                SiteType.STONE_HOUSE -> draw(cell, home, 0xFF5C6670.toInt(), ROCK)

                SiteType.CONCRETE_HOUSE -> draw(cell, home, ROCK, PAPER)

                SiteType.TOWER -> draw(
                    cell,
                    List(8) {
                        if (it == 0) {
                            "..####.."
                        } else if (it % 2 == 1) {
                            "..#oo#.."
                        } else {
                            "..####.."
                        }
                    },
                    ROCK,
                )

                SiteType.FIELD -> draw(
                    cell,
                    List(8) {
                        if (it % 2 ==
                            0
                        ) {
                            "########"
                        } else {
                            "++++++++"
                        }
                    },
                    0xFF7A5230.toInt(),
                    0xFFB9C24A.toInt(),
                )

                SiteType.STORE -> draw(
                    cell,
                    listOf("........", "..####..", ".######.", ".++++++.", ".+#++#+.", ".++++++.", ".+#++#+.", ".++++++."),
                    WOOD,
                    GOLD,
                )

                SiteType.WELL -> draw(
                    cell,
                    listOf("........", "..####..", ".#++++#.", ".#++++#.", ".#++++#.", ".#++++#.", "..####..", "........"),
                    ROCK,
                    WATER,
                )

                SiteType.CHANNEL -> draw(
                    cell,
                    List(8) {
                        if (it in
                            3..4
                        ) {
                            "########"
                        } else if (it == 2 || it == 5) {
                            "++++++++"
                        } else {
                            "........"
                        }
                    },
                    WATER,
                    WOOD,
                )

                SiteType.ROAD -> draw(cell, List(8) { if (it in 2..5) "########" else "........" }, 0xFFC9B48A.toInt())

                SiteType.BRIDGE -> draw(
                    cell,
                    List(8) {
                        if (it == 1 ||
                            it == 6
                        ) {
                            "oooooooo"
                        } else if (it in 2..5) {
                            "#+#+#+#+"
                        } else {
                            "........"
                        }
                    },
                    WOOD,
                    0xFFB98A58.toInt(),
                )

                SiteType.WALL -> draw(
                    cell,
                    List(8) {
                        if (it < 2) {
                            "........"
                        } else if (it % 2 == 0) {
                            "###o###o"
                        } else {
                            "#o###o##"
                        }
                    },
                    ROCK,
                )

                SiteType.WORKSHOP -> draw(cell, works, WOOD, 0xFFB98A58.toInt())

                SiteType.POWER_WORKS -> draw(cell, works, 0xFF5C6670.toInt(), GOLD)

                SiteType.SCHOOL -> draw(cell, home, WATER, PAPER)

                // A heart, because a red cross on white is a protected emblem
                SiteType.HOSPITAL -> draw(
                    cell,
                    listOf("++++++++", "+##++##+", "########", "########", "+######+", "++####++", "+++##+++", "++++++++"),
                    PAPER,
                    0xFF2A8C82.toInt(),
                )
            }
        }
    }

    /** Grey dots around 128, as many lighter as darker. */
    private fun ground() {
        val light = "20100201 01021020 10200102 02010210 21001020 00212001 12000210 01120002".split(' ')
        for (y in 0 until AtlasLayout.DETAIL_SIZE) {
            for (x in 0 until AtlasLayout.DETAIL_SIZE) {
                val grey = when (light[y][x]) {
                    '1' -> 114
                    '2' -> 142
                    else -> 128
                }
                set(AtlasLayout.DETAIL, x, y, 0xFF000000.toInt() or grey * 0x010101)
            }
        }
    }

    /** A crown is a Perpetual, a cross on the body is sick, small is a child, corners are around someone followed. */
    private fun person(flags: Int) {
        val cell = AtlasLayout.person(flags)
        val body = if (flags and 4 != 0) {
            listOf("........", "........", "........", "...++...", "...++...", "..####..", "..####..", "...##...")
        } else {
            listOf("........", "...++...", "...++...", "..####..", ".######.", ".######.", "..####..", "..#..#..")
        }
        val top = body.indexOfFirst { '+' in it }
        draw(cell, body, if (flags and 1 != 0) GOLD else PAPER, 0xFFB07A50.toInt(), outline = true)
        if (flags and 1 != 0) for (x in intArrayOf(5, 7, 8, 10)) for (y in 0..1) set(cell, x, top * 2 - 2 + y, INK)
        if (flags and 2 != 0) cross(cell, 8, top * 2 + 7)
        if (flags and 8 != 0) corners(cell)
    }

    /** A diamond is a Perpetual, a cross is sick, small is a child, corners are around someone followed. */
    private fun personDot(flags: Int) {
        val cell = AtlasLayout.personDot(flags)
        val radius = if (flags and 4 != 0) 4 else 6
        for (y in 0 until AtlasLayout.CELL) {
            for (x in 0 until AtlasLayout.CELL) {
                val dx = 2 * x - 15
                val dy = 2 * y - 15
                val inside = if (flags and 1 !=
                    0
                ) {
                    abs(dx) + abs(dy) <= 2 * radius + 2
                } else {
                    dx * dx + dy * dy <= 4 * radius * radius
                }
                if (inside) set(cell, x, y, if (flags and 1 != 0) GOLD else PAPER)
            }
        }
        outline(cell)
        if (flags and 2 != 0) cross(cell, 8, 8)
        if (flags and 8 != 0) corners(cell)
    }

    private fun cross(cell: Int, x: Int, y: Int) {
        for (i in -2..1) {
            for (j in -1..0) {
                set(cell, x + i, y + j, 0xFF1E7F4F.toInt())
                set(cell, x + j, y + i, 0xFF1E7F4F.toInt())
            }
        }
    }

    private fun corners(cell: Int) {
        for (i in 0..3) {
            for (x in intArrayOf(i, 15 - i)) {
                for (y in intArrayOf(0, 15)) {
                    set(cell, x, y, PAPER)
                    set(cell, y, x, PAPER)
                }
            }
        }
    }

    private fun draw(cell: Int, rows: List<String>, colour: Int, second: Int = colour, outline: Boolean = false) {
        for (y in 0 until AtlasLayout.CELL) {
            for (x in 0 until AtlasLayout.CELL) {
                when (rows[y / 2][x / 2]) {
                    '#' -> set(cell, x, y, colour)
                    '+' -> set(cell, x, y, second)
                    'o' -> set(cell, x, y, INK)
                }
            }
        }
        if (outline) outline(cell)
    }

    /** Ink around the picture, so that it shows on every ground. */
    private fun outline(cell: Int) {
        val filled = BooleanArray(256) { get(cell, it % 16, it / 16) != 0 }
        for (i in filled.indices) {
            if (filled[i]) continue
            val x = i % 16
            val y = i / 16
            val beside = (x > 0 && filled[i - 1]) || (x < 15 && filled[i + 1]) || (y > 0 && filled[i - 16]) || (y < 15 && filled[i + 16])
            if (beside) set(cell, x, y, INK)
        }
    }

    private fun at(cell: Int, x: Int, y: Int): Int {
        val top = cell / AtlasLayout.COLUMNS * AtlasLayout.CELL + y
        return top * AtlasLayout.SIZE + cell % AtlasLayout.COLUMNS * AtlasLayout.CELL + x
    }

    private fun get(cell: Int, x: Int, y: Int) = pixels[at(cell, x, y)]

    private fun set(cell: Int, x: Int, y: Int, colour: Int) {
        pixels[at(cell, x, y)] = colour
    }

    private companion object {
        val SQUARE = List(8) { if (it in 2..5) "..####.." else "........" }
        val BEAST = listOf("........", ".....##.", "#....###", ".######.", ".######.", ".######.", ".#.#.#..", ".#.#.#..")
        val SMALL_BEAST = listOf("........", "........", "........", ".....#..", ".....##.", "#.#####.", ".######.", "..#..#..")
        val BIRD = listOf("........", "........", "....##..", "#...###.", "######..", ".#####..", "...#....", "...##...")
        val FISH = listOf("........", "........", "#..###..", "##.####.", ".######o", "##.####.", "#..###..", "........")
        val SHELL = listOf("........", "........", "........", "..####..", ".#o##o#.", ".#o##o#.", "..####..", "........")

        /** The species of spec 3.4. Those made by the player come after them. */
        fun shapeOf(species: Int) = when (species) {
            5, 7 -> SMALL_BEAST
            6 -> BIRD
            11, 12 -> FISH
            13 -> SHELL
            else -> BEAST
        }

        /** A strong colour of this [hue], 0 to 359. */
        fun colour(hue: Int): Int {
            fun channel(shift: Int): Int {
                val h = (hue + shift) % 360
                val part = when {
                    h < 60 -> h / 60f
                    h < 180 -> 1f
                    h < 240 -> (240 - h) / 60f
                    else -> 0f
                }
                return (70 + 160 * part).toInt()
            }
            return 0xFF000000.toInt() or (channel(120) shl 16) or (channel(0) shl 8) or channel(240)
        }
    }
}
