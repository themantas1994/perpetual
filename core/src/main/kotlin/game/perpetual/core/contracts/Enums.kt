package game.perpetual.core.contracts

// The order of the entries is part of the contract: arrays, masks and saves use the ordinals.

enum class Deposit { COPPER, TIN, LEAD, IRON, PRECIOUS_METAL, LODESTONE, SULFUR, SALTPETRE, COAL, OIL, BAUXITE, URANIUM }

enum class WaterKind { RIVER, LAKE, SEA }

enum class Habitat { LAND, SHORE, WATER }

enum class Sex { F, M }

enum class Need { HUNGER, THIRST, FATIGUE, COLD, SOCIAL }

enum class Trait { STRENGTH, ENDURANCE, DEXTERITY, CURIOSITY, MEMORY, SOCIABILITY, TEMPER, FERTILITY }

/** What a body can stand. */
enum class Tol { WARMTH_MIN, WARMTH_MAX, OXYGEN_MIN, POISON_MAX, SALT_MAX }

enum class Purpose { FOOD, WATER, WARMTH, SHELTER, HEALTH, SAFETY, TRAVEL, MAKE, RECORD, TEACH, STUDY, POWER }

enum class Instinct { EAT, DRINK, SLEEP, MOVE, SHELTER_NATURAL, FLEE, FIGHT_BODY, MATE, CARE_FOR_YOUNG, CALL_OUT, IMITATE }

enum class Mode {
    HARVEST_ANIMAL,
    FARM,
    HERD,
    PREPARE,
    PRESERVE,
    CARRY,
    TRACK,
    TRADE,
    SUPPLY_WATER,
    CLEAN_WATER,
    FIRE,
    INSULATE,
    BUILD_HOME,
    BUILD_AID,
    HABITAT,
    RESHAPE,
    TREAT,
    PREVENT,
    MIDWIFE,
    CLEAN_AIR,
    SLOW_AGEING,
    ARM,
    GUARD,
    ORDER,
    FORESEE,
    CROSS_WATER,
    MOVE_FAST,
    BUILD_WAY,
    SPACE,
    EXTRACT,
    CRAFT,
    SMELT,
    FACTORY,
    RECORD,
    LEDGER,
    LINK,
    TALK,
    CLASS,
    BROADCAST,
    STUDY,
    COMPUTE,
    FUEL_MAKE,
    MACHINE,
    ELECTRIC,
}

enum class Good {
    FOOD,
    WATER,
    WOOD,
    STONE,
    FIBRE,
    HIDE,
    CLAY,
    SAND,
    COPPER,
    TIN,
    LEAD,
    IRON,
    PRECIOUS_METAL,
    LODESTONE,
    SULFUR,
    SALTPETRE,
    COAL,
    OIL,
    BAUXITE,
    URANIUM,
    TOOLS,
    MEDICINE,
}

enum class SiteType {
    NONE,
    HUT,
    HOUSE,
    STONE_HOUSE,
    CONCRETE_HOUSE,
    TOWER,
    FIELD,
    STORE,
    WELL,
    CHANNEL,
    ROAD,
    BRIDGE,
    WALL,
    WORKSHOP,
    POWER_WORKS,
    SCHOOL,
    HOSPITAL,
}

enum class DeathCause { HUNGER, THIRST, COLD, HEAT, POISON, SUFFOCATION, DISEASE, ACCIDENT, VIOLENCE, CHILDBIRTH, AGE, GOD }

enum class RecordMaterial { CLAY, STONE, HIDE, PAPER, PRINT, DIGITAL }

enum class DisasterKind { STORM, DROUGHT, FLOOD, FIRE, DISEASE, CALM }

/** The ordinal is the bit number in a tag mask. The JSON name is [key]. */
enum class ResourceTag(val key: String) {
    FIRE("fire"),
    HOT_FIRE("hotFire"),
    COAL("coal"),
    OIL("oil"),
    STONE("stone"),
    SHARP_STONE("sharpStone"),
    CLAY("clay"),
    SAND("sand"),
    SOIL("soil"),
    COPPER("copper"),
    TIN("tin"),
    LEAD("lead"),
    PRECIOUS_METAL("preciousMetal"),
    IRON("iron"),
    LODESTONE("lodestone"),
    SULFUR("sulfur"),
    SALTPETRE("saltpetre"),
    BAUXITE("bauxite"),
    URANIUM("uranium"),
    WATER("water"),
    FRESH_WATER("freshWater"),
    SALT_WATER("saltWater"),
    FISH_WATER("fishWater"),
    RIVER("river"),
    WOOD("wood"),
    FIBRE("fibre"),
    EDIBLE("edible"),
    SAP("sap"),
    ANIMAL("animal"),
    BIG_ANIMAL("bigAnimal"),
    TAME_ANIMAL("tameAnimal"),
    POWER("power"),
}
