package game.perpetual.core.behaviour.craft

/** The tunable numbers of the modes CROSS_WATER to ELECTRIC (spec 4.8). Those marked (T) are not in the specification. */
object CraftRates {
    // CROSS_WATER
    const val DROWNING = 0.004f
    const val WATER_SPEED = 6f
    const val RANGE_RAFT = 3
    const val RANGE_SAIL = 15
    const val RANGE_SHIP = 60

    /** No day on land goes further than this, so water further off was never crossed that day. (T) */
    const val LAND_DAY = 12

    // MOVE_FAST
    const val SPEED_GAIN = 0.5f

    // BUILD_WAY
    const val ROAD_DAYS = 5f
    const val BRIDGE_DAYS = 30f

    /** Tiles of road out of a village in each of four directions, and the furthest neighbour a road is built towards. (T) */
    const val ROAD_LENGTH = 10
    const val ROAD_TO_NEIGHBOUR = 40

    /** How far from home a crossing is looked for, and the widest river or ridge that is crossed. (T) */
    const val CROSSING_RANGE = 10
    const val SPAN = 4

    /** Ground of this hardness wants a tunnel. */
    const val HARD_GROUND = 7f

    // SPACE
    const val MISSION_DAYS = 50f
    const val MISSION_OIL = 20f
    const val MISSION_BAUXITE = 20f
    const val MISSION_BASE = 0.5f
    const val MISSION_PER_E = 0.05f
    const val MISSION_MOST = 0.98f
    const val MISSION_STUDY = 20f
    const val MISSION_IRON = 50f
    const val MISSION_PRECIOUS = 5f
    const val CREW = 3

    // EXTRACT
    const val UNITS_PER_E = 2f
    const val MINED_PER_UNIT = 4f

    /** Units of a good for each member above which only one a day goes on with each action. (T) */
    const val KEEP = 5f

    /** How far from home they walk to dig. What lies further is fetched by ship or rail while they work at home. (T) */
    const val WALK_TO_DIG = 10

    // CRAFT, SMELT, FACTORY, FUEL_MAKE
    const val CRAFT_TOOLS = 0.5f
    const val SMELT_TOOLS = 1f
    const val FACTORY_TOOLS = 2f
    const val MATERIAL = 0.2f
    const val FUEL = 0.5f
    const val FUEL_PER_WOOD = 1.5f

    /** What a workshop or a school adds to the work that made it (spec 4.9). */
    const val SITE_BONUS = 0.2f

    // Sites of a settlement stand at most this far from its home
    const val TOWN_RANGE = 5

    // Pollution of a works, a day (spec 2.10)
    const val CARBON = 0.00002f
    const val AIR_POISON = 0.000005f
    const val TAINT = 0.2f
    const val TAINT_BESIDE = 0.05f
    const val URANIUM_TAINT = 0.02f

    // ELECTRIC
    const val WORKS_DAYS = 200f
    const val POWERED_DAYS = 30
    const val POWER_PER_E = 3f

    // RECORD
    const val RECORD_DAYS = 10f
    const val COPIES = 5

    // LEDGER and LINK
    const val LEDGER_PER_E = 0.05f
    const val LEDGER_MOST = 0.5f
    const val CREDIT = 0.2f
    const val LINK_PER_E = 20f

    // TALK, CLASS, BROADCAST
    const val PUPIL_RANGE = 3
    const val ADULT_YEARS = 18

    /** No node of the tree may be learned before this age. */
    const val PUPIL_AGE = 2

    /** People near a teacher who are looked at in one day: for company, and for a lesson beside those they have a bond with. (T) */
    const val LOOKED_AT = 24

    /** Listeners whom a day of talk keeps company. (T) */
    const val LISTENERS = 10
    const val TALK_COMPANY = 30f
    const val CLASS_PER_E = 5f
    const val BROADCAST_PER_E = 0.002f

    // COMPUTE
    const val COMPUTE_STUDY = 2f
}
