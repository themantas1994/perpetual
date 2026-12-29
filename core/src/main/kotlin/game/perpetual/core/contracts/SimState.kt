package game.perpetual.core.contracts

/** The whole world. The simulation thread owns it; the save format writes every field except [tree]. */
class SimState(val spec: WorldSpec, val tree: TechTree) {
    var tick: Tick = 0

    /** The next id for a person, animal, settlement, soul, record or language. Never reused. */
    var nextId: Int = 1
    var name: String = ""
    val world: World = World(spec.side, spec.latitude)
    val plantSpecies: ArrayList<PlantSpecies> = ArrayList()
    val animalSpecies: ArrayList<AnimalSpecies> = ArrayList()

    /** Biomass, `tile * 24 + species`. */
    val plants: ByteArray = ByteArray(world.tiles * Limits.MAX_PLANT_SPECIES)

    /** `region * 24 * 2`: the shift in warmth and in poison tolerance, by region of 16 x 16 tiles and species. */
    val plantShift: FloatArray = FloatArray(squares(spec.side, REGION) * Limits.MAX_PLANT_SPECIES * 2)
    val animals: Animals = Animals()
    val humans: Humans = Humans(tree.nodes.size, tree.actions.size)

    /** By human id: living people, and those who died since `MemorySystem` last ran. Sort the ids before going through them. */
    val minds: HashMap<Int, Mind> = HashMap()
    val souls: ArrayList<Soul> = ArrayList()

    /** Ids of the waiting souls, the next to be born first. */
    val soulQueue: ArrayDeque<Int> = ArrayDeque()

    /** In the order of their ids. */
    val settlements: ArrayList<Settlement> = ArrayList()
    val records: ArrayList<Record> = ArrayList()

    /** By [Strain.slot]. */
    val strains: Array<Strain?> = arrayOfNulls(STRAINS)
    val chronicle: ArrayList<SimEvent> = ArrayList()

    /** For each node the tick when it was first known, -1 for never. */
    val firstKnown: IntArray = IntArray(tree.nodes.size) { -1 }
    var unborn: Int = 0
    val languages: ArrayList<Language> = ArrayList()

    /** For each tile a bit per [ResourceTag], as of the last rebuild of the [ResourceIndex]. */
    val supply: IntArray = IntArray(world.tiles)

    /** `block * 2`: the phenomena of the current and of the previous 30 days. */
    val signs: LongArray = LongArray(squares(spec.side, Limits.BLOCK) * 2)

    /** Raised since the last tick ended. [SimContext.events] is this list. */
    val events: ArrayList<SimEvent> = ArrayList()
    val jobs: ArrayList<Job> = ArrayList()

    /** The position is `tick / 365`. */
    val years: ArrayList<YearCount> = ArrayList()

    /** For each node 0 if nobody holds it, 1 if a living person does, 2 if only souls or records do. */
    val nodeState: ByteArray = ByteArray(tree.nodes.size)

    /** Human ids, at most 20. No system reads them except `kill`, for [SimEvent.keep]. */
    val pins: ArrayList<Int> = ArrayList()

    init {
        world.airBase = spec.air
        world.air = spec.air
    }

    fun settlement(id: Int): Settlement? {
        var low = 0
        var high = settlements.size - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = settlements[middle]
            if (found.id == id) return found
            if (found.id < id) low = middle + 1 else high = middle - 1
        }
        return null
    }

    private companion object {
        /** Tiles along one side of a region in which plants adapt (spec 3.3). */
        const val REGION = 16

        /** Strains alive at once (spec 4.13). */
        const val STRAINS = 8

        fun squares(side: Int, size: Int): Int = ((side + size - 1) / size).let { it * it }
    }
}
