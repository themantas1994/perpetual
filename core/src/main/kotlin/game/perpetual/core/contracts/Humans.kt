package game.perpetual.core.contracts

/**
 * One slot per person. Slots 0 until [count] are alive; [remove] puts the last one in the gap. Only [add] and [remove] change
 * [count] and [id]. An array with several values per person says so; the rest have one.
 */
class Humans(nodeCount: Int, actionCount: Int, capacity: Int = Limits.MAX_HUMANS) {
    private val columns = SlotColumns(capacity)
    private val index = IdIndex(capacity)

    var count: Int = 0
    val id: IntArray = columns.ints()
    val name: Array<String?> = columns.strings()

    /** [Sex] ordinal. */
    val sex: ByteArray = columns.bytes()

    /** The mother's id, -1 for none. */
    val mother: IntArray = columns.ints(empty = -1)

    /** The father's id, -1 for none. */
    val father: IntArray = columns.ints(empty = -1)
    val bornTick: IntArray = columns.ints()
    val tile: IntArray = columns.ints()

    /** A settlement id, -1 for none. */
    val settlement: IntArray = columns.ints(empty = -1)

    /** A soul id, -1 for none. */
    val soul: IntArray = columns.ints(empty = -1)

    /** `slot * 2 * 20`: for each of two children 8 traits, 6 looks, the maximum age and 5 tolerances. */
    val unbornGenes: FloatArray = columns.floats(perSlot = 2 * 20)
    val studyDays: FloatArray = columns.floats()

    /** When they joined their settlement. */
    val settledTick: IntArray = columns.ints()
    val slowAgeingUntil: IntArray = columns.ints()
    val awayUntil: IntArray = columns.ints()

    /** `slot * 8 + Trait.ordinal`. */
    val traits: FloatArray = columns.floats(perSlot = 8)

    /** `slot * 6`: skin, hair colour, hair curl, eye colour, height, build. */
    val looks: FloatArray = columns.floats(perSlot = 6)
    val maxAgeYears: FloatArray = columns.floats()

    /** `slot * 5 + Tol.ordinal`. */
    val tolerance: FloatArray = columns.floats(perSlot = 5)
    val health: FloatArray = columns.floats()

    /** `slot * 5 + Need.ordinal`. */
    val needs: FloatArray = columns.floats(perSlot = 5)
    val wound: FloatArray = columns.floats()
    val clothing: FloatArray = columns.floats()

    /** `slot * DeathCause.size + DeathCause.ordinal`: health lost to each cause, decays 1/30 a day. */
    val harm: FloatArray = columns.floats(perSlot = DeathCause.entries.size)

    /** A strain, -1 for none. */
    val infection: ByteArray = columns.bytes(empty = -1)
    val infectionDays: ByteArray = columns.bytes()

    /** The best TREAT effect of the present infection, 0 for none. */
    val treated: FloatArray = columns.floats()

    /** `slot * 8 + Strain.slot`: immune before this tick. */
    val immuneUntil: IntArray = columns.ints(perSlot = 8)

    /** -1 when not pregnant. */
    val dueTick: IntArray = columns.ints(empty = -1)

    /** The father's id, -1 for none. */
    val unbornFather: IntArray = columns.ints(empty = -1)

    /** How many children are on the way. */
    val unborn: ByteArray = columns.bytes()

    /** `slot * 2`: a soul id for each child, -1 for none. */
    val unbornSouls: IntArray = columns.ints(perSlot = 2, empty = -1)

    /** `slot * 6`: a bit set of nodes. */
    val known: LongArray = columns.longs(perSlot = 6)

    /** `slot * nodeCount + node`. */
    val skill: ByteArray = columns.bytes(perSlot = nodeCount)

    /** `slot * nodeCount + node`, in units of 30 days. */
    val lastUsed: ShortArray = columns.shorts(perSlot = nodeCount)

    /** A bit per [Phenomenon]. */
    val phenomena: LongArray = columns.longs()

    /** `slot * 18`, in tenths: 5 material properties, 12 deposits, `min(hardness, edge)`. */
    val bestSeen: ByteArray = columns.bytes(perSlot = 18)

    /** `slot * 18`, as [bestSeen]. */
    val bestHandled: ByteArray = columns.bytes(perSlot = 18)

    /** `slot * 10 + Counter.ordinal`. */
    val experience: ShortArray = columns.shorts(perSlot = Counter.entries.size)

    /** `slot * (11 + actionCount)`: the instincts, then the actions. */
    val did: ShortArray = columns.shorts(perSlot = Instinct.entries.size + actionCount)

    /** [Purpose] ordinal, -1 for none. */
    val purpose: ByteArray = columns.bytes(empty = -1)

    /** An action's index, -1 for none. */
    val action: ShortArray = columns.shorts(empty = -1)

    /** A tile, -1 for none. */
    val target: IntArray = columns.ints(empty = -1)
    val workLeft: FloatArray = columns.floats()

    /** The tile of the home they sleep in, -1 for none. Who reads it checks that the site is still a home. */
    val home: IntArray = columns.ints(empty = -1)

    /** What they worked at today, as an index in [did], -1 for nothing. */
    val doing: ShortArray = columns.shorts(empty = -1)

    /** Food eaten from the store less food put in, never below 0. */
    val foodDebt: FloatArray = columns.floats()

    /** `slot * 8`: 512 bits, of which `id mod 512` says that they have met that person. */
    val met: LongArray = columns.longs(perSlot = 8)

    init {
        require(nodeCount <= 6 * Long.SIZE_BITS) { "known holds 384 nodes, not $nodeCount" }
    }

    /** The slot of the living person [id], or -1. */
    fun slotOf(id: Int): Int = if (id < 0) -1 else index.find(id)

    /** Takes [amount] of health for this [cause]. Someone who loses 5 or more plans again at once (spec 4.5). Nobody dies here. */
    fun hurt(slot: Int, cause: DeathCause, amount: Float) {
        health[slot] = maxOf(0f, health[slot] - amount)
        harm[slot * DeathCause.entries.size + cause.ordinal] += amount
        if (amount >= 5f) purpose[slot] = -1
    }

    /** Takes the next slot for the person [id] and returns it. Every other value is 0, or -1 where that means none. */
    fun add(id: Int): Int {
        check(count < this.id.size) { "no room for another person" }
        require(slotOf(id) < 0) { "person $id is there already" }
        columns.clear(count)
        this.id[count] = id
        index.put(id, count)
        return count++
    }

    fun remove(slot: Int) {
        require(slot in 0 until count) { "nobody in slot $slot" }
        index.remove(id[slot])
        count--
        if (slot == count) return
        columns.copy(count, slot)
        index.put(id[slot], slot)
    }
}
