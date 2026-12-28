package game.perpetual.core.contracts

/** [other] is a person's id, or -1. [otherName] outlives them. */
class Memory(
    val tick: Tick,
    val kind: EventKind,
    val other: Int,
    val tile: TileIndex,
    val tag: String?,
    val feeling: Byte,
    var weight: Float,
    val otherName: String? = null,
)

/** [other] is a person's id. */
class Bond(val other: Int, var kind: BondKind, var strength: Float)

enum class BondKind { PARENT, CHILD, PARTNER, FRIEND, RIVAL }

/** What a living person carries beside the arrays of [Humans]. Kept by human id in [SimState.minds]. */
class Mind(val memories: ArrayList<Memory>, val bonds: ArrayList<Bond>, val languages: IntArray)

class PastLife(val name: String, val bornTick: Tick, val diedTick: Tick, val tile: TileIndex, val cause: DeathCause)

/** What survives a Perpetual's death. [waitingSince] is -1 while the soul is in a body or a womb. */
class Soul(
    val id: Int,
    val firstName: String,
    var waitingSince: Tick,
    val pastLives: ArrayList<PastLife>,
    var memories: ArrayList<Memory>,
    var bonds: ArrayList<Bond>,
    var languages: IntArray,
    var known: LongArray,
    var skill: ByteArray,
    var phenomena: Long,
    var bestSeen: ByteArray,
    var bestHandled: ByteArray,
    var experience: ShortArray,
    var did: ShortArray,
)

class Language(val id: Int, val parent: Int, val splitTick: Tick)

/** [stock] is by [Good] ordinal. */
class Settlement(
    val id: Int,
    var name: String,
    var home: TileIndex,
    var language: Int,
    val parentLanguage: Int,
    val splitTick: Tick,
    val foundedTick: Tick,
    val stock: FloatArray,
    var hearthLit: Boolean,
    var toolLevel: Float,
    var machinePower: Float,
    var order: Float,
)

class Record(
    val id: Int,
    val node: Int,
    val tile: TileIndex,
    val language: Int,
    val material: RecordMaterial,
    val author: Int,
    val tick: Tick,
    var condition: Float,
)

class Strain(
    val slot: Int,
    val name: String,
    val route: Route,
    val spread: Float,
    val lethality: Float,
    val days: Int,
    val immunityDays: Int,
    val bornTick: Tick,
)

enum class Route { CONTACT, WATER, ANIMAL, FOOD }
