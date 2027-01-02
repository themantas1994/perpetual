# 13. Contracts (Kotlin signatures)

These are the shared types. Assignment W0 creates them exactly; afterwards only the overseer changes them. All live in `:core` under `game.perpetual.core.contracts` unless shown. No Android types. These are signatures: bodies, starting values and array sizes that follow from the comments are left out.

**Fixed index orders:** phenomena in the order of `Phenomenon` (the table in 5.3), experiences in the order of `Counter` (the table in 5.4, without `did:`), instincts in the order of `Instinct`, nodes and actions in the order of the data file.

```kotlin
typealias Tick = Int          // days since world start
typealias TileIndex = Int     // y * side + x

object Limits {
    const val MAX_HUMANS = 10_000; const val TAPER_FROM = 8_000; const val MAX_ANIMALS = 20_000
    const val DAYS_PER_YEAR = 365; const val MAX_AGE_LOW = 108f; const val MAX_AGE_HIGH = 132f
    const val ORDINARY_MEMORIES = 100; const val MAX_MATERIALS = 200; const val MAX_WATER_BODIES = 200
    const val MAX_PLANT_SPECIES = 24; const val MAX_ANIMAL_SPECIES = 40
    const val MAX_SETTLEMENTS = 512; const val MAX_RECORDS = 4_000; const val BLOCK = 8
    const val BREATHE_OXYGEN = 3f; const val FIRE_OXYGEN = 5f
}

enum class Deposit { COPPER, TIN, LEAD, IRON, PRECIOUS_METAL, LODESTONE, SULFUR, SALTPETRE, COAL, OIL, BAUXITE, URANIUM }
enum class WaterKind { RIVER, LAKE, SEA }
enum class Habitat { LAND, SHORE, WATER }
enum class Sex { F, M }
enum class Need { HUNGER, THIRST, FATIGUE, COLD, SOCIAL }
enum class Trait { STRENGTH, ENDURANCE, DEXTERITY, CURIOSITY, MEMORY, SOCIABILITY, TEMPER, FERTILITY }
enum class Tol { WARMTH_MIN, WARMTH_MAX, OXYGEN_MIN, POISON_MAX, SALT_MAX }
enum class Purpose { FOOD, WATER, WARMTH, SHELTER, HEALTH, SAFETY, TRAVEL, MAKE, RECORD, TEACH, STUDY, POWER }
enum class Instinct { EAT, DRINK, SLEEP, MOVE, SHELTER_NATURAL, FLEE, FIGHT_BODY, MATE, CARE_FOR_YOUNG, CALL_OUT, IMITATE }
enum class Mode { HARVEST_ANIMAL, FARM, HERD, PREPARE, PRESERVE, CARRY, TRACK, TRADE, SUPPLY_WATER, CLEAN_WATER, FIRE,
    INSULATE, BUILD_HOME, BUILD_AID, HABITAT, RESHAPE, TREAT, PREVENT, MIDWIFE, CLEAN_AIR, SLOW_AGEING, ARM, GUARD,
    ORDER, FORESEE, CROSS_WATER, MOVE_FAST, BUILD_WAY, SPACE, EXTRACT, CRAFT, SMELT, FACTORY, RECORD, LEDGER, LINK,
    TALK, CLASS, BROADCAST, STUDY, COMPUTE, FUEL_MAKE, MACHINE, ELECTRIC }
enum class Good { FOOD, WATER, WOOD, STONE, FIBRE, HIDE, CLAY, SAND, COPPER, TIN, LEAD, IRON, PRECIOUS_METAL, LODESTONE,
    SULFUR, SALTPETRE, COAL, OIL, BAUXITE, URANIUM, TOOLS, MEDICINE }
enum class SiteType { NONE, HUT, HOUSE, STONE_HOUSE, CONCRETE_HOUSE, TOWER, FIELD, STORE, WELL, CHANNEL, ROAD, BRIDGE,
    WALL, WORKSHOP, POWER_WORKS, SCHOOL, HOSPITAL }
enum class DeathCause { HUNGER, THIRST, COLD, HEAT, POISON, SUFFOCATION, DISEASE, ACCIDENT, VIOLENCE, CHILDBIRTH, AGE, GOD }
enum class RecordMaterial { CLAY, STONE, HIDE, PAPER, PRINT, DIGITAL }
enum class DisasterKind { STORM, DROUGHT, FLOOD, FIRE, DISEASE, CALM }

/** Ordinal is the bit number in a tag mask. The JSON name is `key`. */
enum class ResourceTag(val key: String) {
    FIRE("fire"), HOT_FIRE("hotFire"), COAL("coal"), OIL("oil"), STONE("stone"), SHARP_STONE("sharpStone"), CLAY("clay"),
    SAND("sand"), SOIL("soil"), COPPER("copper"), TIN("tin"), LEAD("lead"), PRECIOUS_METAL("preciousMetal"), IRON("iron"),
    LODESTONE("lodestone"), SULFUR("sulfur"), SALTPETRE("saltpetre"), BAUXITE("bauxite"), URANIUM("uranium"),
    WATER("water"), FRESH_WATER("freshWater"), SALT_WATER("saltWater"), FISH_WATER("fishWater"), RIVER("river"),
    WOOD("wood"), FIBRE("fibre"), EDIBLE("edible"), SAP("sap"), ANIMAL("animal"), BIG_ANIMAL("bigAnimal"),
    TAME_ANIMAL("tameAnimal"), POWER("power")
}
/** Ordinal = bit in Signs and Humans.phenomena; the order of 5.3. The JSON id is the camelCase form. */
enum class Phenomenon { NATURAL_FIRE, COOKED_BY_FIRE, SPARKS, NIGHT_SKY, ANIMAL_TRACKS, DEAD_ANIMAL, COLD_NIGHT, FISH_SEEN,
    ILLNESS_SEEN, WOUND_SEEN, BIRTH_SEEN, DROUGHT, DRIED_FOOD, BENT_BRANCH, FLOATING_LOG, COLORED_EARTH, SEED_SPROUTING, YOUNG_ANIMAL,
    CLAY_HARDENED, SPOILED_FOOD, FLOOD, SOIL_TIRED, RICH_GROWTH, TANNED_HIDE, FERMENTED_FOOD, SALT_CRUST, HEAVY_LOAD, ORE_CHANGED,
    VIOLENCE_SEEN, CHARRED_WOOD, WIND_FIRE, ROLLING_LOG, WIND_PUSH, MELTED_SAND, HOT_FURNACE, FLOWING_WATER, HARDENED_POWDER, EPIDEMIC,
    PULP_DRIED, SMOKE_ILLNESS, LIGHT_BENT, ASH_AND_FAT, STEAM, LODESTONE_PULL, FLASH_BURN, FLOODED_SHAFT, MILKER_IMMUNITY, STATIC_SPARK,
    OIL_SEEP, ELASTIC_SAP, LIGHT_DARKENS, BIRD_FLIGHT, ICE_FORMED, MOULD_KILLS, PEST_SWARM, POLLUTION }          // 56
/** Ordinal = position in Humans.experience; the order of 5.4. GROUP_YEARS and CROWDED_LIVING are kept in days, nothing else is. */
enum class Counter { GROUP_YEARS, BIRTHS_ATTENDED, STORES_KEPT, DEATHS_SEEN, STRANGERS_MET, DEBTS_HELD, LAND_DISPUTES, DISPUTES_SEEN,
    PUPILS_TAUGHT, CROWDED_LIVING }
/** Help that work gives a whole settlement. `days` = how long it holds; `adds` = a day's work is summed, else the best counts. */
enum class Aid(val days: Int, val adds: Boolean) {
    TRACKING(1, true),       // 0.05 x E, added to hunting
    BUILDING(1, false),      // 0.2 x E (BUILD_AID)
    CREDIT(1, false),        // 0.2 (lend, invest)
    LIGHT(1, false),         // 0.1 work time
    MACHINES(1, true),       // machinePower
    MEALS(1, true),          // people covered by PREPARE
    MEAL_GAIN(1, false),     // 0.2, or 0.3 for cook
    SAFE_MEALS(1, true),     // people covered by cook or pasteurise
    WATER_CARRIED(1, true),  // people covered
    WATER_RANGE(1, false),   // 5 + 2E tiles
    CLEANED(1, true),        // people covered by CLEAN_WATER
    CLEANING(1, false),      // its E
    GUARD(1, false),         // E
    LEDGER(1, false),        // 0.05 x E, at most 0.5
    PREVENTION(30, false),   // E
    WARNING(30, false),      // 1 = warned
    SEASONS(365, false),     // 0.1 harvest
    LINK(30, false) }        // 20 x E tiles

// ---- Randomness
interface Rng { fun nextLong(): Long; fun float(): Float; fun int(n: Int): Int; fun chance(p: Float): Boolean
    fun normal(mean: Float, sd: Float): Float; var state: LongArray }
enum class Stream { WORLD_GEN, ENVIRONMENT, NATURE, BEHAVIOUR, KNOWLEDGE, LIFECYCLE, DISEASE, PERPETUAL, GOD, NAMES }

// ---- World
class Material(val id: Int, var name: String, var colour: Int, var hardness: Float, var edge: Float, var fertility: Float,
    var poison: Float, var fuel: Float, val deposits: FloatArray /* Deposit.ordinal */)
class WaterBody(val id: Int, var name: String, var kind: WaterKind, var salt: Float, var poison: Float, var acid: Float,
    var nourishment: Float, var emptyDays: Int = -1) // -1 until it first has a tile, then days without one
data class Air(val oxygen: Float, val carbonDioxide: Float, val poison: Float, val warmth: Float, val rain: Float)
class TileHold(val tile: TileIndex, val moisture: Int?, val fatigue: Int?, val taint: Int?)
class Storm(val tile: TileIndex, val radius: Int, var daysLeft: Int)   // a natural storm lasts one day and is not stored
class World(val side: Int, val latitude: Float) {
    val tiles: Int = side * side
    val material = ByteArray(tiles); val water = ByteArray(tiles); val mined = ByteArray(tiles); val moisture = ByteArray(tiles)
    val fireDays = ByteArray(tiles); val floodDays = ByteArray(tiles); val fatigue = ByteArray(tiles); val taint = ByteArray(tiles)
    val siteType = ByteArray(tiles); val siteLevel = ByteArray(tiles); val siteCondition = ByteArray(tiles)
    val materials = ArrayList<Material>(); val bodies = ArrayList<WaterBody>()
    val powered = ByteArray(tiles)   // ELECTRIC sets 30, EnvironmentSystem lowers it by 1 a day; a POWER_WORKS tile with powered > 0 supplies `power`
    val carrion = ByteArray(tiles); val carrionDays = ByteArray(tiles)   // food left by the dead and its age in days
    val litByPerson = ByteArray(tiles)   // 1 while the fire on a tile was lit by a person or spread from one; else it is natural fire (5.3)
    val tended = ShortArray(tiles)   // days of work on a FIELD since the last harvest window; 0 when a site is made, changed or removed
    val storms = ArrayList<Storm>()
    val holds = ArrayList<TileHold>()   // at most one per tile; saved in WRLD
    fun body(id: Int): WaterBody?   // body ids 1..200 are reused, so an id is not a position in `bodies`; a material's id is its position
    var airBase: Air; var air: Air; var droughtDaysLeft: Int; var windy: Boolean }   // bytes above 127 are read with toInt() and 0xFF
data class WorldSpec(val seed: Long, val side: Int, val seaLevel: Float, val latitude: Float, val richness: Float,
    val air: Air, val founders: Int, val perpetualFounders: Int,
    val blank: Boolean = false) // all Loam, no water, no special rock

// ---- Life
class PlantSpecies(val id: Int, var name: String, var colour: Int, var growth: Float, var woody: Float, var fibre: Float,
    var edible: Float, var sap: Float, var habitat: Habitat, val tolerance: FloatArray /* Tol.ordinal */,
    var alive: Boolean = false) // seen alive at the last count; NatureSystem alone writes it
class AnimalSpecies(val id: Int, var name: String, var colour: Int, var eatsPlants: IntArray, var eatsAnimals: IntArray,
    var size: Float, var temper: Float, var speed: Int, var litter: Int, var gestationDays: Int, var matureDays: Int,
    var lifespanDays: Int, var habitat: Habitat, var flies: Boolean, var capShare: Float, val tolerance: FloatArray,
    var alive: Boolean = false) // as PlantSpecies
class Animals(capacity: Int = Limits.MAX_ANIMALS) {     // slots 0 until count are alive; removal swaps the last one in
    var count: Int; val id: IntArray; val species: ByteArray; val tile: IntArray; val bornTick: IntArray; val energy: FloatArray
    val health: FloatArray; val female: BooleanArray; val dueTick: IntArray /* -1 none */; val owner: IntArray /* settlement, -1 wild */
    val temper: FloatArray; val tolerance: FloatArray /* slot*5 + Tol.ordinal */; val unbornTolerance: FloatArray /* slot*5 */
    val restUntil: IntArray /* no new pregnancy before this tick */
    fun slotOf(id: Int): Int /* -1 if not alive */
    fun add(id: Int): Int /* new slot, cleared */; fun remove(slot: Int) }

// ---- People: one slot per person; slots 0 until count are alive; removal swaps the last one in
class Humans(nodeCount: Int, actionCount: Int, capacity: Int = Limits.MAX_HUMANS) {
    var count: Int; val id: IntArray; val name: Array<String?>; val sex: ByteArray; val mother: IntArray; val father: IntArray
    val bornTick: IntArray; val tile: IntArray; val settlement: IntArray; val soul: IntArray /* -1 none */
    val unbornGenes: FloatArray /* slot*2*20: 8 traits, 6 looks, maximum age, 5 tolerances */; val studyDays: FloatArray
    val settledTick: IntArray /* when they joined their settlement */; val slowAgeingUntil: IntArray; val awayUntil: IntArray
    val traits: FloatArray /* slot*8 */; val looks: FloatArray /* slot*6 */; val maxAgeYears: FloatArray; val tolerance: FloatArray /* slot*5 */
    val health: FloatArray; val needs: FloatArray /* slot*5 */; val wound: FloatArray; val clothing: FloatArray
    val harm: FloatArray /* slot * DeathCause.size, health lost, decays 1/30 a day */
    val infection: ByteArray /* strain, -1 none */; val infectionDays: ByteArray
    val treated: FloatArray /* best TREAT E of the present infection, 0 none */
    val immuneUntil: IntArray /* slot*8, by Strain.slot: immune before this tick */
    val dueTick: IntArray /* -1 none */; val unbornFather: IntArray; val unborn: ByteArray; val unbornSouls: IntArray /* slot*2, -1 none */
    val known: LongArray /* slot*6 bit set */; val skill: ByteArray /* slot*nodeCount */; val lastUsed: ShortArray /* slot*nodeCount, in 30-day units */
    val phenomena: LongArray; val bestSeen: ByteArray /* slot*18, tenths */; val bestHandled: ByteArray /* slot*18, tenths */
    val experience: ShortArray /* slot*10 */; val did: ShortArray /* slot*(11 + actionCount) */
    val purpose: ByteArray; val action: ShortArray; val target: IntArray; val workLeft: FloatArray
    val home: IntArray /* tile of the home site they sleep in, -1 none; a reader checks that the site is still a home */
    val doing: ShortArray /* what they worked at today, index as in `did`, -1 nothing */
    val foodDebt: FloatArray /* food eaten from the store less food put in, never below 0 */
    val met: LongArray /* slot*8: bit (other id mod 512) = already met */
    fun hurt(slot: Int, cause: DeathCause, amount: Float) {
        health[slot] = maxOf(0f, health[slot] - amount)
        harm[slot * DeathCause.entries.size + cause.ordinal] += amount
        if (amount >= 5f) purpose[slot] = -1 }   // plans again at once (4.5 "they are hurt")
    fun slotOf(id: Int): Int /* -1 if not alive */; fun add(id: Int): Int /* new slot, cleared */; fun remove(slot: Int) }
class Memory(val tick: Tick, val kind: EventKind, val other: Int, val tile: TileIndex, val tag: String?, val feeling: Byte, var weight: Float,
    val otherName: String? = null)
class Bond(val other: Int, var kind: BondKind, var strength: Float)
enum class BondKind { PARENT, CHILD, PARTNER, FRIEND, RIVAL }
class Mind(val memories: ArrayList<Memory>, val bonds: ArrayList<Bond>, var languages: IntArray)      // by human id
class PastLife(val name: String, val bornTick: Tick, val diedTick: Tick, val tile: TileIndex, val cause: DeathCause)
// waitingSince: the tick it began waiting. Kept while the soul is in a womb, -1 only once it is in a born body.
// A soul is waiting only if its id is in `soulQueue`. `inhabit` sets -1. A soul that enters a womb straight from death gets the death tick.
class Soul(val id: Int, val firstName: String, var waitingSince: Tick, val pastLives: ArrayList<PastLife>,
    var memories: ArrayList<Memory>, var bonds: ArrayList<Bond>, var languages: IntArray, var known: LongArray, var skill: ByteArray,
    var phenomena: Long, var bestSeen: ByteArray, var bestHandled: ByteArray, var experience: ShortArray, var did: ShortArray)
class Language(val id: Int, val parent: Int, val splitTick: Tick)
class Settlement(val id: Int, var name: String, var home: TileIndex, var language: Int, val parentLanguage: Int, val splitTick: Tick,
    val foundedTick: Tick, val stock: FloatArray /* Good.ordinal */, var hearthLit: Boolean, var toolLevel: Float, var order: Float,
    val founders: IntArray = IntArray(0),             // human ids
    var hungryDays: Int = 0,                          // days in a row with average hunger over 60
    var edibleAverage: Float = -1f,                   // yearly running average of edible biomass within 5 tiles, -1 not measured
    var violenceRate: Float = 0f,                     // 0..1, see 4.14
    var epidemicSince: Tick = -1,
    var keptFood: Float = 0f, var keptRate: Float = 0f,   // part of stock[FOOD] treated by PRESERVE, and its daily loss
    var spoiledFood: Float = 0f,                      // food lost to spoilage, fading 1/30 a day
    var foodDays: Int = 0,                            // days in a row with food in the store
    val trust: HashMap<Int, Float> = HashMap(),       // by settlement id; sort the ids before going through them
    val aid: FloatArray = FloatArray(Aid.entries.size),       // in force
    val aidToday: FloatArray = FloatArray(Aid.entries.size),  // being gathered
    val aidUntil: IntArray = IntArray(Aid.entries.size)) {
    fun raise(a: Aid, value: Float) { val i = a.ordinal; aidToday[i] = if (a.adds) aidToday[i] + value else maxOf(aidToday[i], value) }
    fun turnDay(tick: Tick) { for (a in Aid.entries) { val i = a.ordinal; val t = aidToday[i]; aidToday[i] = 0f
        if (tick >= aidUntil[i] || t >= aid[i]) { aid[i] = t; aidUntil[i] = tick + a.days } } } }

/** Work of several days or people, not finished. At most one per tile and action. */
class Job(val tile: TileIndex, val action: Int, val settlement: Int, var workLeft: Float)
class YearCount(var births: Int = 0, val deaths: IntArray = IntArray(DeathCause.entries.size))
class Record(val id: Int, val node: Int, val tile: TileIndex, val language: Int, val material: RecordMaterial, val author: Int,
    val tick: Tick, var condition: Float)
class Strain(val slot: Int, val name: String, val route: Route, val spread: Float, val lethality: Float, val days: Int,
    val immunityDays: Int, val bornTick: Tick)
enum class Route { CONTACT, WATER, ANIMAL, FOOD }

// ---- Knowledge
sealed interface Exposure {
    data class MaterialSeen(val handled: Boolean, val min: Map<String, Float>) : Exposure
    data class DepositSeen(val handled: Boolean, val anyOf: List<Deposit>, val min: Float) : Exposure
    data class PhenomenonSeen(val index: Int) : Exposure                      // Phenomenon.ordinal
    data class Experience(val index: Int, val atLeast: Int) : Exposure        // Counter.ordinal
    data class Did(val index: Int, val atLeast: Int) : Exposure }             // 0..10 instincts, then actions
class TechNode(val index: Int, val id: String, val name: String, val era: Int, val knowledge: IntArray, val knowledgeAny: List<IntArray>,
    val exposure: List<Exposure>, val needs: IntArray /* one tag mask per group */, val gives: IntArray, val improves: IntArray,
    val visible: Boolean, val minAge: Int, val dailyChance: Float)
class ActionDef(val index: Int, val id: String, val serves: Purpose, val mode: Mode, val tier: Int, val givenBy: Int)
class TechTree(val nodes: List<TechNode>, val actions: List<ActionDef>, val phenomena: List<String>, val version: Int) {
    fun node(id: String): TechNode; fun action(id: String): ActionDef }

// ---- Events, commands
enum class EventKind { BIRTH, DEATH, REBIRTH, INJURY, DISCOVERY, LESSON, GIFT, FIRST_SIGHT, JOURNEY, DISASTER, PARTNERED,
    RECORD_LOST, KNOWLEDGE_LOST, KNOWLEDGE_DORMANT, SETTLEMENT_FOUNDED, SETTLEMENT_ENDED, EPIDEMIC, EXTINCTION, WORLD_EMPTY }
class SimEvent(val tick: Tick, val kind: EventKind, val actor: Int = -1, val other: Int = -1, val tile: TileIndex = -1, val tag: String? = null,
    val actorName: String? = null, val otherName: String? = null, // names outlive the people
    val keep: Boolean = false)   // goes into the chronicle
enum class Refusal { UNKNOWN_MATERIAL, UNKNOWN_BODY, UNKNOWN_SPECIES, UNKNOWN_NODE, NOT_FOUND, OUT_OF_MAP, EMPTY_SELECTION, LIMIT_REACHED,
    HUMAN_LIMIT, ANIMAL_LIMIT, VALUE_OUT_OF_RANGE, NAME_TAKEN, NAME_EMPTY, NO_FOOD_GIVEN, WRONG_HABITAT, ON_WATER, ALREADY_KNOWN,
    NOT_KNOWN, ALREADY_SET, SOUL_NOT_WAITING, NOTHING_TO_AFFECT, NO_OXYGEN_FOR_FIRE, NOTHING_TO_UNDO }
sealed interface CommandResult { data class Ok(val newId: Int = -1) : CommandResult; data class Refused(val reason: Refusal) : CommandResult }
class HumanPatch(val name: String? = null, val tile: TileIndex? = null, val health: Float? = null, val needs: Map<Need, Float> = emptyMap(),
    val traits: Map<Trait, Float> = emptyMap(), val tolerance: Map<Tol, Float> = emptyMap(), val maxAgeYears: Float? = null,
    val ageYears: Float? = null, val wound: Float? = null)
class AnimalPatch(val health: Float? = null, val energy: Float? = null, val ageDays: Int? = null, val tile: TileIndex? = null,
    val tameOwner: Int? = null, val tolerance: Map<Tol, Float> = emptyMap())
class SettlementPatch(val name: String? = null, val stock: Map<Good, Float> = emptyMap(), val order: Float? = null)
class AirPatch(val oxygen: Float? = null, val carbonDioxide: Float? = null, val poison: Float? = null, val warmth: Float? = null, val rain: Float? = null)
sealed interface Command {
    class Paint(val tiles: IntArray, val material: Int) : Command
    class PaintWater(val tiles: IntArray, val body: Int) : Command
    class CreateWater(val body: WaterBody) : Command
    class EditWater(val body: WaterBody) : Command
    class SetAir(val patch: AirPatch) : Command
    class DefineMaterial(val material: Material) : Command
    class DefinePlant(val species: PlantSpecies) : Command      // together these two are "DefineSpecies" in 08
    class DefineAnimal(val species: AnimalSpecies) : Command
    class SpawnAnimals(val species: Int, val tile: TileIndex, val count: Int) : Command
    class SetPlants(val tiles: IntArray, val species: Int, val biomass: Int) : Command
    class EditAnimal(val id: Int, val patch: AnimalPatch) : Command
    class RemoveAnimal(val id: Int) : Command
    class PlaceHuman(val tile: TileIndex, val sex: Sex, val ageYears: Float, val perpetual: Boolean) : Command
    class EditHuman(val id: Int, val patch: HumanPatch) : Command
    class GrantNode(val human: Int, val node: Int) : Command
    class ForgetNode(val human: Int, val node: Int) : Command
    class EditMemory(val human: Int, val index: Int) : Command
    class Heal(val id: Int) : Command
    class Kill(val id: Int) : Command
    class SetPerpetual(val id: Int, val value: Boolean) : Command
    class RemoveSoul(val soul: Int) : Command
    class RemoveRecord(val id: Int) : Command
    class EditSite(val tile: TileIndex, val type: SiteType, val level: Int, val condition: Int) : Command
    class EditSettlement(val id: Int, val patch: SettlementPatch) : Command
    class Disaster(val kind: DisasterKind, val tile: TileIndex, val radius: Int) : Command
    class EditTile(val tile: TileIndex, val moisture: Int? = null, val fatigue: Int? = null, val taint: Int? = null, val hold: Boolean = false) : Command
    object UndoPaint : Command }

// ---- State and systems
class SimState(val spec: WorldSpec, val tree: TechTree) {
    var tick: Tick; var nextId: Int; var name: String; val world: World; val plantSpecies: ArrayList<PlantSpecies>; val animalSpecies: ArrayList<AnimalSpecies>
    val plants: ByteArray /* tile*24 + species */; val plantShift: FloatArray /* region*24*2 */
    val animals: Animals; val humans: Humans; val minds: HashMap<Int, Mind>; val souls: ArrayList<Soul>; val soulQueue: ArrayDeque<Int>
    val settlements: ArrayList<Settlement>; val records: ArrayList<Record>; val strains: Array<Strain?>; val chronicle: ArrayList<SimEvent>
    val firstKnown: IntArray /* node -> tick, -1 never */; var unborn: Int; val languages: ArrayList<Language>
    val supply: IntArray /* tile -> bit per ResourceTag, as of the last rebuild */
    val signs: LongArray /* block*2: current and previous 30-day window */
    val events: ArrayList<SimEvent> /* raised since the last tick ended; saved */
    val jobs: ArrayList<Job>
    val years: ArrayList<YearCount> /* index = tick / 365 */
    val nodeState: ByteArray /* per node: 0 held by nobody, 1 by a living person, 2 only by souls or records */
    val pins: ArrayList<Int> /* human ids, at most 20; never read by a system except `kill` (for `keep`) */
    fun settlement(id: Int): Settlement? /* binary search; `settlements` stays in id order */ }
interface Signs { fun raise(tile: TileIndex, phenomenon: Int /* Phenomenon.ordinal */); fun near(tile: TileIndex): Long; fun roll(tick: Tick) }
interface ResourceIndex { fun rebuild(state: SimState); fun rebuildNear(state: SimState, tiles: IntArray)
    fun distance(tag: ResourceTag, tile: TileIndex): Int
    fun mask(tile: TileIndex, reach: Int): Int /* bit per ResourceTag */
    fun restore(state: SimState) /* distances from state.supply; rebuild and rebuildNear also write state.supply */ }
interface SimContext { val signs: Signs; val resources: ResourceIndex; val events: MutableList<SimEvent> /* state.events itself */; fun rng(stream: Stream): Rng }
interface SimSystem { val name: String; fun update(state: SimState, ctx: SimContext) }
interface CommandHandler { fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? /* null = not mine */ }

interface Log { fun error(message: String, cause: Throwable? = null); fun warn(message: String)
    fun info(message: String); fun debug(message: String) }

// ---- What the screen sees
enum class MapMode { NORMAL, FERTILITY, POISON, MOISTURE, WARMTH, SETTLEMENTS, KNOWLEDGE, DEPOSIT }
class Snapshot(val side: Int) { var tick: Tick; val tileColour: IntArray /* 0xFFRRGGBB, like every `colour` */
    val overlay: ByteArray /* bits 0-4 SiteType.ordinal, 0x20 flood, 0x40 fire */
    val animalId: IntArray; val animalTile: IntArray; val animalSpecies: ByteArray; var animalCount: Int
    val humanTile: IntArray; val humanId: IntArray; val humanFlags: ByteArray /* 1 perpetual, 2 sick, 4 child, 8 followed */; var humanCount: Int
    var ticksPerSecond: Float; var news: List<SimEvent> /* newest 20 chronicle entries, oldest first; replaced, never edited */
    var stats: WorldStats }
class WorldStats(val people: Int, val unborn: Int, val perpetuals: Int, val waitingSouls: Int, val animals: Int, val settlements: Int, val nodesKnown: Int)
sealed interface Ref { data class Tile(val index: TileIndex) : Ref; data class Animal(val id: Int) : Ref; data class Human(val id: Int) : Ref
    data class Settlement(val id: Int) : Ref; data class Record(val id: Int) : Ref; data class Soul(val id: Int) : Ref }
sealed interface Row { data class Value(val label: String, val value: String) : Row; data class Bar(val label: String, val value: Float, val max: Float) : Row
    data class Link(val label: String, val ref: Ref, val name: String? = null) : Row   // `label` is a string key; `name` is shown as it is
    data class Story(val event: SimEvent, val index: Int = -1) : Row }   // a memory or event; `index` is the one EditMemory takes
class InspectView(val ref: Ref, val title: String, val sections: List<Pair<String, List<Row>>>, val gone: Boolean)
```

## 13.1 Module functions (who provides what)
```kotlin
// core.engine
fun createRng(seed: Long, stream: Stream): Rng
class Simulation(state: SimState, systems: List<SimSystem>, handlers: List<CommandHandler>, signs: Signs, resources: ResourceIndex,
    rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false) {
    val context: SimContext; fun step(); fun apply(c: Command): CommandResult
    fun fill(s: Snapshot, mode: MapMode = MapMode.NORMAL, deposit: Deposit? = null); fun rngStates(): Map<Stream, LongArray> }
fun newSimulation(state: SimState, rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false): Simulation  // Systems.kt, J1
// core.save
class SaveMeta(val savedAtMillis: Long, val gameVersion: String)     // the app supplies the time; core reads no clock
class SaveHeader(val name: String, val tick: Tick, val seed: Long, val side: Int, val people: Int, val gameVersion: String,
    val treeVersion: Int, val savedAtMillis: Long)
object SaveCodec { fun write(s: SimState, rng: Map<Stream, LongArray>, meta: SaveMeta, out: OutputStream)
    fun read(input: InputStream, tree: TechTree): LoadResult;  fun readHeader(input: InputStream): SaveHeader? /* null if unreadable */ }
sealed interface LoadResult { class Loaded(val state: SimState, val rng: Map<Stream, LongArray>, val report: List<String>) : LoadResult
    class Failed(val reason: SaveError) : LoadResult }
enum class SaveError { NOT_A_SAVE, TOO_NEW, DAMAGED, TOO_LARGE, IO }
// core.world
class EnvironmentSystem : SimSystem;  class PaintHandler : CommandHandler;  class DistanceResourceIndex : ResourceIndex
fun generateWorld(spec: WorldSpec, tree: TechTree): SimState   // steps 1 to 5 of 2.11
fun canBreathe(air: Air): Boolean;  fun canBurn(s: SimState, t: TileIndex): Boolean;  fun fuelAt(s: SimState, t: TileIndex): Float
fun poisonAt(s: SimState, t: TileIndex): Float;  fun growthFactor(s: SimState, t: TileIndex): Float
fun effectiveWarmth(s: SimState, t: TileIndex): Float;  fun waterHarm(b: WaterBody): Float
fun ignite(s: SimState, t: TileIndex, byPerson: Boolean): Boolean   // 2.8: sets fireDays and litByPerson; false if it cannot burn
// core.nature
class NatureSystem : SimSystem;  class NatureHandler : CommandHandler;  fun seedLife(s: SimState, rng: Rng)
// core.humans
class Genes(val traits: FloatArray, val looks: FloatArray, val maxAgeYears: Float, val tolerance: FloatArray)
fun randomGenes(rng: Rng): Genes;  fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes
fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String;  fun appearanceKeys(looks: FloatArray): List<String>
class LifecycleSystem : SimSystem;  fun conceptionFactor(livingPlusUnborn: Int): Float
fun createHuman(s: SimState, tile: TileIndex, sex: Sex, bornTick: Tick, genes: Genes, mother: Int, father: Int, ctx: SimContext): Int
fun kill(s: SimState, id: Int, cause: DeathCause, ctx: SimContext)
object PopulationCap { fun tryReserve(s: SimState, count: Int): Boolean }
class DiseaseSystem : SimSystem;  class MemorySystem : SimSystem;  fun remember(s: SimState, human: Int, m: Memory)
fun placeFounders(s: SimState, ctx: SimContext)                     // step 7 of 2.11, from s.spec
fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float      // 4.15
fun changeBond(s: SimState, a: Int, b: Int, by: Float)              // both directions; makes a FRIEND bond if there is none
fun bondBetween(s: SimState, a: Int, b: Int): Float                 // 0 if none
fun startStrain(s: SimState, rng: Rng, route: Route? = null): Int   // slot, -1 if all 8 are in use
fun infect(s: SimState, slot: Int, strain: Int): Boolean            // false if immune or already sick
// core.behaviour
class BehaviourSystem(modes: Map<Mode, ModeRule>) : SimSystem
interface ModeRule { fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean; fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext)
    fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex   // where to work; -1 = nothing to do
    fun food(s: SimState, slot: Int, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float = 0f }   // food a day is expected to bring or save (4.5)
val lifeModes: Map<Mode, ModeRule>;  val craftModes: Map<Mode, ModeRule>             // B3 and B4; J3 joins them
fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean;  fun effect(s: SimState, slot: Int, a: ActionDef): Float
fun reachOf(s: SimState, slot: Int): Int;  class SettlementSystem : SimSystem
fun needFor(s: SimState, slot: Int, p: Purpose, ctx: SimContext): Float              // 0..100, 4.5
fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext): Float           // best E of that mode they can do now, 0 none
fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float                  // 1 + E/2 of MOVE_FAST
fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float                       // tiles a day, 0 = cannot cross
fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int                         // tiles from land
class ViolenceSystem : SimSystem                                                     // disputes and raids (4.14)
// core.knowledge
object TreeLoader { fun load(json: String): TechTree }  // throws TreeError with node id and reason
class DiscoverySystem : SimSystem;  class TransferSystem : SimSystem
class PhenomenonSigns(state: SimState) : Signs          // reads and writes state.signs
fun meetsNeeds(s: SimState, slot: Int, n: TechNode, ctx: SimContext): Boolean
fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray;  fun forget(s: SimState, human: Int, node: Int): IntArray
fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean;  fun practise(s: SimState, slot: Int, node: Int, days: Float)
fun lookAround(s: SimState, slot: Int)                       // bestSeen within 3 tiles, bestHandled of the tile stood on; called when the tile changes
fun handle(s: SimState, slot: Int, tile: TileIndex)          // bestHandled of a tile dug or worked
fun meet(s: SimState, a: Int, b: Int)                        // slots; strangersMet for both if new
fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int        // node, -1 none (5.7)
fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean            // skill 5 if the conditions of 5.7 hold
// core.perpetual
class PerpetualSystem : SimSystem;  fun onDeath(s: SimState, id: Int, cause: DeathCause, ctx: SimContext);  fun claimSoul(s: SimState): Int
fun releaseSoul(s: SimState, soul: Int);  fun inhabit(s: SimState, child: Int, soul: Int);  fun bodyCan(s: SimState, slot: Int, n: TechNode): Boolean
fun setPerpetual(s: SimState, human: Int, value: Boolean, ctx: SimContext)
fun dreamHome(s: SimState, human: Int): TileIndex            // 7.4, -1 none
// core.god
class GodHandler : CommandHandler
// core.inspect
fun describe(s: SimState, ref: Ref): InspectView
```
`bestSeen` and `bestHandled` hold 18 bytes a person: hardness, edge, fertility, poison, fuel, the 12 deposits, then the pair value `min(hardness, edge)`.

**Rules for these signatures**
- `Simulation`'s constructor calls `resources.rebuild(state)` when `rng` is null, otherwise `resources.restore(state)`. Streams missing from `rng` start from the seed. `rngStates()` returns copies.
- Only `Simulation.step()` calls `signs.roll(tick)`, when `tick % 30 == 0`, before the systems.
- Systems and handlers keep nothing between ticks that cannot be recomputed from `SimState`. The one exception is `PaintHandler`'s undo list, which is lost on load. The save keeps `supply` and `signs` in `WRLD`.
- `fill` and `query` (13.3) change nothing and draw no random numbers.
- `apply` throws if no handler takes the command.
- In `CreateWater`, `DefineMaterial`, `DefinePlant` and `DefineAnimal`, `id = -1` means new; the new id comes back in `Ok.newId`.
- `EnvironmentSystem` deletes a water body when its `emptyDays` reaches 1. `UndoPaint` puts a deleted body back.
- A `Row.Link` with a `name` shows the label and the name ("Mother: Ireka"); without one, only the label. A name comes from the world and is never looked up as a key.
- `:core` packages `assets/data/*.json` as main resources; all data files are read from there.
- `context.events` is `state.events`. At the end of `step()`, `Simulation` adds the events with `keep` to the chronicle, counts every BIRTH and DEATH in `years`, then clears the list.
- **Minds of the dead.** `kill` does not remove `minds[id]`. `MemorySystem` reads the dead person's own bonds, ends each one on the other side, gives the memories, and then removes the minds of everyone with a DEATH event in `state.events`. So `minds` holds the living and, until `MemorySystem` has next run, those who died since it last ran; a save made after a `Kill` command holds them too. To ask whether someone is alive, use `humans.slotOf(id) ≥ 0`, never `minds`.
- `onDeath` copies the memories, bonds and languages into new lists; a soul never shares a list with a mind.
- On rebirth, bonds return through `changeBond(s, child, other, strength / 2)` for each `other` who is alive, so both sides have them.
- **During a tick only `LifecycleSystem` calls `kill`**, because `kill` moves slots while other systems loop over them. Everyone else calls `Humans.hurt`; a sudden death is `hurt(slot, cause, 1000f)`. `LifecycleSystem` kills those at health 0, with the cause of the largest `harm`, or `GOD` if there is none. Commands may call `kill`.
- Code outside `NatureSystem` sets a dead animal's health to 0, and `NatureSystem` removes it. `HARVEST_ANIMAL` is the exception: it takes the food, calls `animals.remove` and raises `DEAD_ANIMAL`.
- `tryReserve(count)` adds `count` to `unborn` if living + unborn + count ≤ 10,000. `createHuman` always uses up one reservation, so every caller reserves first.
- `BehaviourSystem` calls `ModeRule.work` once per person-day, then adds 1 to `did` and calls `practise`. Travel actions are "worked" on each day of travel, which is when drowning is rolled.
- `SettlementSystem` calls `turnDay` once a day. Help therefore works from the next day, so the order of people in the arrays does not matter. Where fewer people are covered than live there, the effect is scaled by covered/members.

## 13.2 System order in a tick
commands → `EnvironmentSystem` → `NatureSystem` → `BehaviourSystem` → `SettlementSystem` → `DiscoverySystem` → `TransferSystem` → `ViolenceSystem` → `DiseaseSystem` → `LifecycleSystem` → `PerpetualSystem` → `MemorySystem` → events to chronicle → tick + 1. The resource index rebuilds inside `EnvironmentSystem` when `tick % 30 == 0`.

## 13.3 App interfaces
W0 writes these exactly, as stubs in `:app`; A6, A5, A9 and B15 fill them. Only the overseer changes them.
```kotlin
// app.session (A6 implements)
enum class Speed { PAUSED, DAY, WEEK, MONTH, MAX }       // 0, 1, 7, 30 ticks a second, unlimited
enum class Heat { NONE, LIGHT, MODERATE, SEVERE }
class SessionStatus(val speed: Speed, val heat: Heat, val frameCap: Int, val crashedAt: Tick? = null, val saveFailed: SaveOutcome.Failed? = null)
sealed interface SaveOutcome {
    class Done(val report: List<String> = emptyList()) : SaveOutcome        // on load: what was dropped (9.7)
    class Failed(val reason: SaveError, val bytesNeeded: Long = 0, val hasBackup: Boolean = false) : SaveOutcome }
class SaveSlot(val slot: String, val header: SaveHeader?)                   // null = unreadable
interface SimSession {
    val latest: AtomicReference<Snapshot?>   // null = no world. Use for one frame, never keep; A6 refills only the oldest of the three
    val inspect: StateFlow<InspectView?>; val status: StateFlow<SessionStatus>   // one section titled `inspect_error`, no rows = "Could not read this" (11.2)
    fun start(state: SimState); fun stop(); fun setSpeed(s: Speed); fun setMapMode(mode: MapMode, deposit: Deposit? = null)
    fun send(c: Command, onResult: (CommandResult) -> Unit)                 // onResult on the main thread
    fun select(ref: Ref?)
    fun pin(human: Int, on: Boolean, onResult: (Boolean) -> Unit)            // false = 20 living people are pinned
    suspend fun <T> query(read: (SimState, SimContext) -> T): T             // on the sim thread: copy out, change nothing, draw no random numbers
    suspend fun slots(): List<SaveSlot>                                     // newest first
    suspend fun save(slot: String): SaveOutcome; suspend fun load(slot: String, backup: Boolean = false): SaveOutcome
    suspend fun export(out: OutputStream): SaveOutcome; suspend fun import(input: InputStream): SaveOutcome }
// app.settings (A6 implements)
enum class Palette { DEFAULT, COLOUR_BLIND_SAFE }
enum class Theme { SYSTEM, LIGHT, DARK }
data class Settings(val autosaveMinutes: Int = 5, val heatLimits: Boolean = true, val frameCap: Int = 60, val keepScreenOn: Boolean = true,
    val palette: Palette = Palette.DEFAULT, val theme: Theme = Theme.SYSTEM, val reduceMotion: Boolean? = null /* null = system */,
    val newsLine: Boolean = true, val pauseOnDiscovery: Boolean = false, val pauseOnPerpetualDeath: Boolean = true,
    val pauseOnLastDeath: Boolean = true, val confirmEndLife: Boolean = true, val tutorialDone: Boolean = false,
    val tileEditing: Boolean = false)
interface SettingsStore { val current: StateFlow<Settings>; suspend fun update(change: (Settings) -> Settings) }
// app.map (A5 fills in)
enum class MapTool { LOOK, PAINT, PLACE }
class MapCamera { val centre: TileIndex; fun zoomBy(factor: Float); fun goTo(tile: TileIndex) }
@Composable fun MapView(session: SimSession, camera: MapCamera, tool: MapTool, brush: Int, reduceMotion: Boolean,
    onTap: (TileIndex) -> Unit, onLongPress: (TileIndex) -> Unit, onStroke: (IntArray) -> Unit, modifier: Modifier = Modifier,
    palette: Palette = Palette.DEFAULT)   // `palette` comes with C5
    // onStroke: once, when the finger lifts: every tile covered with the brush applied, each once
// app.screens.inspector (A9 fills in; A7's World screen hosts it)
@Composable fun InspectorSheet(session: SimSession, onClose: () -> Unit)
// app.ui.text (B15 fills in; until then the kind's name). A7 and B14 call them
fun eventText(res: Resources, e: SimEvent): String;  fun memoryText(res: Resources, e: SimEvent): String   // memory: actor = its owner
```
A save slot is a file name of `a`–`z`, `0`–`9` and `-`, chosen by the screens. `auto` and `auto-1..3` are reserved. A6's class takes its simulation factory (`newSimulation`), folder, settings, clock and heat sensor in its own constructor; J1 wires them.

## 13.4 What each event carries
`actorName` and `otherName` are always filled when there is a name. An INJURY by an animal has `other` −1 and the name of the species as `otherName`; it reads "attacked by a …".

| Kind | Raised by | actor | other | tag | keep |
|---|---|---|---|---|---|
| BIRTH | B5 | child | mother | | no |
| DEATH | B5 `kill` | dead person | soul id, −1 if ordinary | `DeathCause` name | Perpetual or pinned |
| REBIRTH | B12 | child | soul id (`otherName` = first name) | | yes |
| INJURY | B1, B3, B5, B6 | victim | attacker or −1 | `DeathCause` name | no |
| DISCOVERY | B10 | person | | node id | first ever |
| GIFT | B11 `grant` | person | −1, or the index of the node that was asked for when this one came along with it | node id | first ever |
| LESSON | B11 | learner | teacher, −1 for a record or watching | node id | no |
| FIRST_SIGHT | B10 | person | | phenomenon id | no |
| JOURNEY | B2; B4 for a mission that succeeds | person | | none; B4: the action's id | no; B4: yes |
| DISASTER | A3 (drought, natural flood), B13 | −1 | radius; −1 = whole world | `DisasterKind` name | yes; a natural flood only the first of its body in a year (2.6) |
| PARTNERED | B8 | one | the other | | no |
| RECORD_LOST | B11, B13 (`RemoveRecord`); tile = the record's tile, or −1 | −1 | record id | node id | yes |
| KNOWLEDGE_LOST, KNOWLEDGE_DORMANT | B11; tile = the record's tile, or −1 | −1 | | node id | yes |
| SETTLEMENT_FOUNDED, SETTLEMENT_ENDED | B2 | a founder / −1 | settlement id | | yes |
| EPIDEMIC | B6 | −1 | settlement id | strain name | yes |
| EXTINCTION | B1 | −1 | species id | species name | yes |
| WORLD_EMPTY | B5, when the last living person dies | −1 | | | yes |

Natural storms raise no event (about 18 a year). `MemorySystem` alone turns events into memories, so nobody else calls `remember` for an event in this table. Witnesses are people in the same block; for DISASTER, people within the radius.

The memory of a witnessed death has the `DeathCause` name as its tag ("I saw Ona die of hunger"). The memory of a bonded person's death has `<BondKind>:<DeathCause>`, for example `CHILD:HUNGER` ("My child Ona died of hunger"); the bond kind says what the dead person was to the one who remembers. The DEATH event itself keeps the plain cause. In `Row.Story` for a memory the tag is passed on unchanged.
