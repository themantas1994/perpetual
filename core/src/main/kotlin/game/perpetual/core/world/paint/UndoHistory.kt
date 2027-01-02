package game.perpetual.core.world

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.WaterBody

/**
 * What the tiles of one paint stroke held before it: material, water, plants, site and what was mined (spec 2.12). A stroke of
 * plants is [plantsOnly]: taking it back changes nothing else.
 */
internal class Stroke(state: SimState, painted: IntArray, private val plantsOnly: Boolean = false) {
    val tiles = painted.copyOf()
    private val material = ByteArray(tiles.size) { state.world.material[tiles[it]] }
    private val water = ByteArray(tiles.size) { state.world.water[tiles[it]] }
    private val mined = ByteArray(tiles.size) { state.world.mined[tiles[it]] }
    private val siteType = ByteArray(tiles.size) { state.world.siteType[tiles[it]] }
    private val siteLevel = ByteArray(tiles.size) { state.world.siteLevel[tiles[it]] }
    private val siteCondition = ByteArray(tiles.size) { state.world.siteCondition[tiles[it]] }
    private val plants = ByteArray(tiles.size * PLANTS).also {
        for (i in tiles.indices) state.plants.copyInto(it, i * PLANTS, tiles[i] * PLANTS, (tiles[i] + 1) * PLANTS)
    }

    /** The bodies of [water], so that one that is deleted later can be put back. */
    private val bodies: Array<WaterBody?> = Array(tiles.size) { state.world.body(water[it].toInt() and 0xFF) }

    /**
     * Puts the tiles back and says which of them turned from land to water. A body that was replaced under a new id is noted
     * in [history].
     */
    fun restore(state: SimState, history: Iterable<Stroke>): BooleanArray {
        val world = state.world
        val turned = BooleanArray(world.tiles)
        for (i in tiles.indices) {
            val t = tiles[i]
            plants.copyInto(state.plants, t * PLANTS, i * PLANTS, (i + 1) * PLANTS)
            if (plantsOnly) continue
            val body = bodies[i]?.let { bringBack(state, it, history) }
            if (body != null && world.water[t] == 0.toByte()) turned[t] = true
            world.material[t] = material[i]
            world.water[t] = body?.id?.toByte() ?: 0
            world.mined[t] = mined[i]
            val siteChanged =
                world.siteType[t] != siteType[i] || world.siteLevel[t] != siteLevel[i] || world.siteCondition[t] != siteCondition[i]
            if (siteChanged) world.tended[t] = 0
            world.siteType[t] = siteType[i]
            world.siteLevel[t] = siteLevel[i]
            world.siteCondition[t] = siteCondition[i]
            if (body != null) {
                world.fireDays[t] = 0
                world.litByPerson[t] = 0
                body.emptyDays = 0
            }
        }
        return turned
    }

    /** The body that stands for [old] now. If it was deleted it is added again, under a new id if another has taken its own. */
    private fun bringBack(state: SimState, old: WaterBody, history: Iterable<Stroke>): WaterBody? {
        val bodies = state.world.bodies
        if (bodies.any { it === old }) return old
        var body = old
        if (state.world.body(old.id) != null) {
            // With all 200 ids taken, the water goes to the body that has the old one
            val id = freeBodyId(state) ?: return state.world.body(old.id)
            body = WaterBody(id, old.name, old.kind, old.salt, old.poison, old.acid, old.nourishment, old.emptyDays)
            replace(old, body)
            for (stroke in history) stroke.replace(old, body)
        }
        addBody(state, body)
        return body
    }

    private fun replace(old: WaterBody, new: WaterBody) {
        for (i in bodies.indices) if (bodies[i] === old) bodies[i] = new
    }

    private companion object {
        const val PLANTS = Limits.MAX_PLANT_SPECIES
    }
}

/** The lowest id from 1 to 200 that no body has. */
internal fun freeBodyId(state: SimState): Int? = (1..Limits.MAX_WATER_BODIES).firstOrNull { state.world.body(it) == null }

/** Keeps [World.bodies][game.perpetual.core.contracts.World.bodies] in the order of the ids. */
internal fun addBody(state: SimState, body: WaterBody) {
    val bodies = state.world.bodies
    val after = bodies.indexOfFirst { it.id > body.id }
    bodies.add(if (after < 0) bodies.size else after, body)
}
