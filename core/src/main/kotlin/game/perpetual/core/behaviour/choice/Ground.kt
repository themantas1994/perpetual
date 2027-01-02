package game.perpetual.core.behaviour

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** The Chebyshev distance of two tiles (spec 1.7). */
internal fun distance(side: Int, a: Int, b: Int): Int = maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))

internal fun isHomeOrWall(s: SimState, tile: TileIndex): Boolean =
    isHome(s, tile) || s.world.siteType[tile].toInt() == SiteType.WALL.ordinal

/** Whether this is a water tile that has no bridge. */
internal fun isInWater(s: SimState, tile: TileIndex): Boolean =
    s.world.water[tile].toInt() != 0 && s.world.siteType[tile].toInt() != SiteType.BRIDGE.ordinal

/** The tiles within [range] of [centre], itself included, in the order of their index. */
internal inline fun forTilesNear(side: Int, centre: TileIndex, range: Int, action: (TileIndex) -> Unit) {
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
        for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) action(ny * side + nx)
    }
}

/** Whether somebody on foot can step from [from] to its neighbour [to]. Nobody slips between two water tiles that touch at a corner. */
internal fun isStepOnFoot(s: SimState, from: TileIndex, to: TileIndex): Boolean {
    if (isInWater(s, to)) return false
    val side = s.world.side
    if (from % side == to % side || from / side == to / side) return true
    return !isInWater(s, from / side * side + to % side) || !isInWater(s, to / side * side + from % side)
}

/** The land nearest to [from], the lowest index among equals, -1 for none within [range]. */
internal fun nearestLand(s: SimState, from: TileIndex, range: Int): TileIndex {
    for (away in 0..range) forTilesNear(s.world.side, from, away) { if (s.world.water[it].toInt() == 0) return it }
    return -1
}

/** Brings someone who is in the water with nothing to cross it to land within 3 tiles, or drowns them (spec 2.12). */
internal fun swim(s: SimState, slot: Int) {
    val land = nearestLand(s, s.humans.tile[slot], BehaviourRates.SWIM_RANGE)
    if (land < 0) {
        s.humans.hurt(slot, DeathCause.ACCIDENT, BehaviourRates.SUDDEN_DEATH)
    } else {
        s.humans.tile[slot] = land
    }
}
