package game.perpetual.core.world

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType

private const val REACH = 3
private const val SUDDEN_DEATH = 1000f

/**
 * Moves people and land animals off the tiles that have just [turned] to water, to the nearest land within 3 tiles, or drowns
 * them (spec 2.12). As in a flood, those who are away are safe and only land animals that cannot fly are touched. Call it
 * when the whole stroke is painted. Whoever stands on a bridge, which undo can put back together with the water, stays there.
 */
internal fun putAshore(state: SimState, turned: BooleanArray) {
    val bridge = SiteType.BRIDGE.ordinal.toByte()
    val sinks = BooleanArray(turned.size) { turned[it] && state.world.siteType[it] != bridge }
    val humans = state.humans
    for (slot in 0 until humans.count) {
        if (!sinks[humans.tile[slot]] || humans.awayUntil[slot] > state.tick || humans.health[slot] <= 0) continue
        val land = nearestLand(state, humans.tile[slot])
        if (land < 0) humans.hurt(slot, DeathCause.ACCIDENT, SUDDEN_DEATH) else humans.tile[slot] = land
    }

    val stays = state.animalSpecies.filter { it.habitat != Habitat.LAND || it.flies }.map { it.id }
    val animals = state.animals
    for (slot in 0 until animals.count) {
        if (!sinks[animals.tile[slot]] || animals.health[slot] <= 0) continue
        if ((animals.species[slot].toInt() and 0xFF) in stays) continue
        val land = nearestLand(state, animals.tile[slot])
        if (land < 0) animals.health[slot] = 0f else animals.tile[slot] = land
    }
}

/** The land tile at the smallest Chebyshev distance up to 3, the lowest index among equals, or -1. */
private fun nearestLand(state: SimState, from: Int): Int {
    val side = state.world.side
    val x = from % side
    val y = from / side
    for (distance in 1..REACH) {
        for (ny in maxOf(0, y - distance)..minOf(side - 1, y + distance)) {
            for (nx in maxOf(0, x - distance)..minOf(side - 1, x + distance)) {
                if (state.world.water[ny * side + nx] == 0.toByte()) return ny * side + nx
            }
        }
    }
    return -1
}
