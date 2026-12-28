package game.perpetual.core.contracts

enum class MapMode { NORMAL, FERTILITY, POISON, MOISTURE, WARMTH, SETTLEMENTS, KNOWLEDGE, DEPOSIT }

/** What the map draws. The simulation fills it, the renderer reads it, and it is used again. */
class Snapshot(val side: Int) {
    var tick: Tick = 0

    /** 0xFFRRGGBB, like every `colour`. */
    val tileColour: IntArray = IntArray(side * side)

    /** Bits 0 to 4 hold the [SiteType] ordinal; 0x20 is a flood, 0x40 a fire. */
    val overlay: ByteArray = ByteArray(side * side)
    val animalId: IntArray = IntArray(Limits.MAX_ANIMALS)
    val animalTile: IntArray = IntArray(Limits.MAX_ANIMALS)
    val animalSpecies: ByteArray = ByteArray(Limits.MAX_ANIMALS)
    var animalCount: Int = 0
    val humanTile: IntArray = IntArray(Limits.MAX_HUMANS)
    val humanId: IntArray = IntArray(Limits.MAX_HUMANS)

    /** 1 Perpetual, 2 sick, 4 child, 8 followed. */
    val humanFlags: ByteArray = ByteArray(Limits.MAX_HUMANS)
    var humanCount: Int = 0
    var ticksPerSecond: Float = 0f

    /** The newest 20 chronicle entries, oldest first. The list is replaced, never edited. */
    var news: List<SimEvent> = emptyList()
    var stats: WorldStats = WorldStats(0, 0, 0, 0, 0, 0, 0)
}

class WorldStats(
    val people: Int,
    val unborn: Int,
    val perpetuals: Int,
    val waitingSouls: Int,
    val animals: Int,
    val settlements: Int,
    val nodesKnown: Int,
)
