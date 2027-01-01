package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Tol

private const val LAND: Byte = 0

internal fun isLand(s: SimState, t: TileIndex): Boolean = s.world.water[t] == LAND

/** Whether [t] is the kind of place that [habitat] names. The shore is land with water on one of the tiles around it. */
internal fun suits(s: SimState, habitat: Habitat, t: TileIndex): Boolean = when (habitat) {
    Habitat.LAND -> isLand(s, t)
    Habitat.WATER -> !isLand(s, t)
    Habitat.SHORE -> isLand(s, t) && anyWithin(s.world.side, t, 1) { !isLand(s, it) }
}

/** Whether an animal of this [kind] can stand on [t]. What flies and does not live in water can be anywhere. */
internal fun canStand(s: SimState, kind: AnimalSpecies, t: TileIndex): Boolean =
    (kind.flies && kind.habitat != Habitat.WATER) || suits(s, kind.habitat, t)

/** Whether an animal of this [kind] can stay on [t]: as [canStand], or on a bridge. */
internal fun canStay(s: SimState, kind: AnimalSpecies, t: TileIndex): Boolean = canStand(s, kind, t) ||
    (kind.habitat != Habitat.WATER && (isLand(s, t) || s.world.siteType[t].toInt() == SiteType.BRIDGE.ordinal))

internal fun distance(side: Int, a: TileIndex, b: TileIndex): Int =
    maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))

/** Does [action] with each tile within [radius] of [centre], in the order of their index. */
internal inline fun forSquare(side: Int, centre: TileIndex, radius: Int, action: (TileIndex) -> Unit) {
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - radius)..minOf(side - 1, y + radius)) {
        for (nx in maxOf(0, x - radius)..minOf(side - 1, x + radius)) action(ny * side + nx)
    }
}

internal inline fun anyWithin(side: Int, centre: TileIndex, radius: Int, test: (TileIndex) -> Boolean): Boolean {
    forSquare(side, centre, radius) { if (test(it)) return true }
    return false
}

/** The first tile that passes [test], going outwards from [centre] ring by ring and by index within a ring, or -1. */
internal inline fun nearest(side: Int, centre: TileIndex, radius: Int, test: (TileIndex) -> Boolean): TileIndex {
    if (test(centre)) return centre
    val x = centre % side
    val y = centre / side
    for (ring in 1..radius) {
        val left = maxOf(0, x - ring)
        val right = minOf(side - 1, x + ring)
        for (ny in maxOf(0, y - ring)..minOf(side - 1, y + ring)) {
            val row = ny * side
            // Rows between the first and the last of a ring have only its two ends
            val step = if (ny == y - ring || ny == y + ring) 1 else 2 * ring
            var t = row + if (step == 1 || x >= ring) left else x + ring
            while (t <= row + right) {
                if (test(t)) return t
                t += step
            }
        }
    }
    return -1
}

/**
 * What living in these conditions costs (spec 3.1). The five tolerances start at [at] in [tolerance]; [warmthShift] and
 * [poisonShift] are what plants of a region have got used to.
 */
internal fun stress(
    tolerance: FloatArray,
    at: Int,
    warmth: Float,
    oxygen: Float,
    poison: Float,
    warmthShift: Float = 0f,
    poisonShift: Float = 0f,
): Float = maxOf(0f, tolerance[at + WARMTH_MIN] + warmthShift - warmth) +
    maxOf(0f, warmth - tolerance[at + WARMTH_MAX] - warmthShift) +
    NatureRates.STRESS_PER_OXYGEN * maxOf(0f, tolerance[at + OXYGEN_MIN] - oxygen) +
    maxOf(0f, poison - tolerance[at + POISON_MAX] - poisonShift)

/** [value] as a whole number, rounded up with the chance of its fraction. */
internal fun byChance(rng: Rng, value: Float): Int {
    val whole = value.toInt()
    return if (rng.chance(value - whole)) whole + 1 else whole
}

internal val WARMTH_MIN = Tol.WARMTH_MIN.ordinal
internal val WARMTH_MAX = Tol.WARMTH_MAX.ordinal
internal val OXYGEN_MIN = Tol.OXYGEN_MIN.ordinal
internal val POISON_MAX = Tol.POISON_MAX.ordinal
internal val SALT_MAX = Tol.SALT_MAX.ordinal
internal val TOLERANCES = Tol.entries.size
