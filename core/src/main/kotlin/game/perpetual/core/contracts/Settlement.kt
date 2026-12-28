package game.perpetual.core.contracts

/** Help that work gives a whole settlement. It holds for [days]. If it [adds], a day's work is summed, otherwise the best counts. */
enum class Aid(val days: Int, val adds: Boolean) {
    TRACKING(1, true), // 0.05 x E, added to hunting
    BUILDING(1, false), // 0.2 x E (BUILD_AID)
    CREDIT(1, false), // 0.2 (lend, invest)
    LIGHT(1, false), // 0.1 work time
    MACHINES(1, true), // machinePower
    MEALS(1, true), // people covered by PREPARE
    MEAL_GAIN(1, false), // 0.2, or 0.3 for cook
    SAFE_MEALS(1, true), // people covered by cook or pasteurise
    WATER_CARRIED(1, true), // people covered
    WATER_RANGE(1, false), // 5 + 2E tiles
    CLEANED(1, true), // people covered by CLEAN_WATER
    CLEANING(1, false), // its E
    GUARD(1, false), // E
    LEDGER(1, false), // 0.05 x E, at most 0.5
    PREVENTION(30, false), // E
    WARNING(30, false), // 1 = warned
    SEASONS(365, false), // 0.1 harvest
    LINK(30, false), // 20 x E tiles
}

/** [founders] are human ids. [stock] is by [Good] ordinal, and [aid], [aidToday] and [aidUntil] are by [Aid] ordinal. */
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
    var order: Float,
    val founders: IntArray = IntArray(0),
    /** Days in a row with an average hunger over 60. */
    var hungryDays: Int = 0,
    /** The yearly running average of edible biomass within 5 tiles, -1 until it is measured. */
    var edibleAverage: Float = -1f,
    /** From 0 to 1 (spec 4.14). */
    var violenceRate: Float = 0f,
    /** -1 when there is no epidemic. */
    var epidemicSince: Tick = -1,
    /** The part of the food in [stock] that PRESERVE treated. */
    var keptFood: Float = 0f,
    /** The share of [keptFood] lost each day. */
    var keptRate: Float = 0f,
    /** Food lost to spoilage, fading 1/30 a day. */
    var spoiledFood: Float = 0f,
    /** Days in a row with food in the store. */
    var foodDays: Int = 0,
    /** By settlement id. Sort the ids before going through them. */
    val trust: HashMap<Int, Float> = HashMap(),
    /** The help in force. */
    val aid: FloatArray = FloatArray(Aid.entries.size),
    /** The help being gathered today. */
    val aidToday: FloatArray = FloatArray(Aid.entries.size),
    /** The tick at which the help in force ends. */
    val aidUntil: IntArray = IntArray(Aid.entries.size),
) {
    /** Adds a person's work of today. It helps from tomorrow. */
    fun raise(a: Aid, value: Float) {
        val i = a.ordinal
        aidToday[i] = if (a.adds) aidToday[i] + value else maxOf(aidToday[i], value)
    }

    /** Puts today's help in force where the old help has ended or is no better. Called once a day. */
    fun turnDay(tick: Tick) {
        for (a in Aid.entries) {
            val i = a.ordinal
            val today = aidToday[i]
            aidToday[i] = 0f
            if (tick >= aidUntil[i] || today >= aid[i]) {
                aid[i] = today
                aidUntil[i] = tick + a.days
            }
        }
    }
}

/** Work of several days or people that is not finished. At most one per tile and [action]. */
class Job(val tile: TileIndex, val action: Int, val settlement: Int, var workLeft: Float)
