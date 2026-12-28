package game.perpetual.core.contracts

/** [tolerance] is by [Tol] ordinal. [alive] says that the last count found some; `NatureSystem` alone writes it. */
class PlantSpecies(
    val id: Int,
    var name: String,
    var colour: Int,
    var growth: Float,
    var woody: Float,
    var fibre: Float,
    var edible: Float,
    var sap: Float,
    var habitat: Habitat,
    val tolerance: FloatArray,
    var alive: Boolean = false,
)

/** [eatsPlants] and [eatsAnimals] hold species ids. The rest is as in [PlantSpecies]. */
class AnimalSpecies(
    val id: Int,
    var name: String,
    var colour: Int,
    var eatsPlants: IntArray,
    var eatsAnimals: IntArray,
    var size: Float,
    var temper: Float,
    var speed: Int,
    var litter: Int,
    var gestationDays: Int,
    var matureDays: Int,
    var lifespanDays: Int,
    var habitat: Habitat,
    var flies: Boolean,
    var capShare: Float,
    val tolerance: FloatArray,
    var alive: Boolean = false,
)

/**
 * One slot per animal. Slots 0 until [count] are alive; [remove] puts the last one in the gap. Only [add] and [remove] change
 * [count] and [id].
 */
class Animals(capacity: Int = Limits.MAX_ANIMALS) {
    private val columns = SlotColumns(capacity)
    private val index = IdIndex(capacity)

    var count: Int = 0
    val id: IntArray = columns.ints()
    val species: ByteArray = columns.bytes()
    val tile: IntArray = columns.ints()
    val bornTick: IntArray = columns.ints()
    val energy: FloatArray = columns.floats()
    val health: FloatArray = columns.floats()
    val female: BooleanArray = columns.booleans()

    /** -1 when not pregnant. */
    val dueTick: IntArray = columns.ints(empty = -1)

    /** A settlement id, -1 for a wild animal. */
    val owner: IntArray = columns.ints(empty = -1)
    val temper: FloatArray = columns.floats()

    /** `slot * 5 + Tol.ordinal`. */
    val tolerance: FloatArray = columns.floats(perSlot = 5)

    /** `slot * 5 + Tol.ordinal`. */
    val unbornTolerance: FloatArray = columns.floats(perSlot = 5)

    /** No new pregnancy before this tick. */
    val restUntil: IntArray = columns.ints()

    /** The slot of the living animal [id], or -1. */
    fun slotOf(id: Int): Int = if (id < 0) -1 else index.find(id)

    /** Takes the next slot for the animal [id] and returns it. Every other value is 0, or -1 where that means none. */
    fun add(id: Int): Int {
        check(count < this.id.size) { "no room for another animal" }
        require(slotOf(id) < 0) { "animal $id is there already" }
        columns.clear(count)
        this.id[count] = id
        index.put(id, count)
        return count++
    }

    fun remove(slot: Int) {
        require(slot in 0 until count) { "no animal in slot $slot" }
        index.remove(id[slot])
        count--
        if (slot == count) return
        columns.copy(count, slot)
        index.put(id[slot], slot)
    }
}
