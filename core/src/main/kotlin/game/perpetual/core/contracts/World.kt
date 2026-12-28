package game.perpetual.core.contracts

/** A kind of land. Its [id] is its position in [World.materials]. [deposits] is by [Deposit] ordinal. */
class Material(
    val id: Int,
    var name: String,
    var colour: Int,
    var hardness: Float,
    var edge: Float,
    var fertility: Float,
    var poison: Float,
    var fuel: Float,
    val deposits: FloatArray,
)

/** Water tiles that share one chemistry. [emptyDays] is -1 until the body first has a tile, then the days without one. */
class WaterBody(
    val id: Int,
    var name: String,
    var kind: WaterKind,
    var salt: Float,
    var poison: Float,
    var acid: Float,
    var nourishment: Float,
    var emptyDays: Int = -1,
)

data class Air(val oxygen: Float, val carbonDioxide: Float, val poison: Float, val warmth: Float, val rain: Float)

/** Values the player holds on a tile (`EditTile`); null leaves that one free. */
class TileHold(val tile: TileIndex, val moisture: Int?, val fatigue: Int?, val taint: Int?)

/** A storm made by the player. A natural storm lasts one day and is not stored. */
class Storm(val tile: TileIndex, val radius: Int, var daysLeft: Int)

/** The map. Every array has one entry per tile; a byte that can pass 127 is read with `toInt() and 0xFF`. */
class World(val side: Int, val latitude: Float) {
    val tiles: Int = side * side
    val material = ByteArray(tiles)

    /** 0 is land, otherwise the id of a water body. */
    val water = ByteArray(tiles)
    val mined = ByteArray(tiles)
    val moisture = ByteArray(tiles)
    val fireDays = ByteArray(tiles)
    val floodDays = ByteArray(tiles)
    val fatigue = ByteArray(tiles)
    val taint = ByteArray(tiles)
    val siteType = ByteArray(tiles)
    val siteLevel = ByteArray(tiles)
    val siteCondition = ByteArray(tiles)
    val materials = ArrayList<Material>()
    val bodies = ArrayList<WaterBody>()

    /** ELECTRIC sets 30 and `EnvironmentSystem` lowers it by 1 a day. A POWER_WORKS tile above 0 supplies `power`. */
    val powered = ByteArray(tiles)

    /** Food left by the dead. */
    val carrion = ByteArray(tiles)

    /** The age of [carrion] in days. */
    val carrionDays = ByteArray(tiles)

    /** 1 while the fire on a tile was lit by a person or spread from one that was. Any other fire is natural (spec 5.3). */
    val litByPerson = ByteArray(tiles)

    /** Days on which a FIELD was worked since its last harvest. 0 when a site is made, changed or removed. */
    val tended = ShortArray(tiles)
    val storms = ArrayList<Storm>()

    /** At most one per tile. Saved in `WRLD`. */
    val holds = ArrayList<TileHold>()

    var airBase: Air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)
    var air: Air = airBase
    var droughtDaysLeft: Int = 0
    var windy: Boolean = false

    /** The body with this [id], or null. Ids 1 to 200 are reused, so an id is not a position in [bodies]. */
    fun body(id: Int): WaterBody? {
        // Most ids do match their position, which saves the search
        if (id in 1..bodies.size && bodies[id - 1].id == id) return bodies[id - 1]
        for (i in bodies.indices) if (bodies[i].id == id) return bodies[i]
        return null
    }
}

/** What a new world is made from. [blank] is all Loam, with no water and no special rock. */
data class WorldSpec(
    val seed: Long,
    val side: Int,
    val seaLevel: Float,
    val latitude: Float,
    val richness: Float,
    val air: Air,
    val founders: Int,
    val perpetualFounders: Int,
    val blank: Boolean = false,
)
