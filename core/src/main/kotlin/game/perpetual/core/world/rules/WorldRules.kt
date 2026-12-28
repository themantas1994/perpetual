package game.perpetual.core.world

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody

fun canBreathe(air: Air): Boolean = air.oxygen >= Limits.BREATHE_OXYGEN

/** Whether a fire can start or go on here (spec 2.8). A tile that burns already can burn too. */
fun canBurn(s: SimState, t: TileIndex): Boolean = s.world.water[t] == NONE &&
    s.world.floodDays[t] == NONE &&
    s.world.air.oxygen >= Limits.FIRE_OXYGEN &&
    fuelAt(s, t) >= WorldRates.BURNING_FUEL

fun fuelAt(s: SimState, t: TileIndex): Float {
    if (s.world.water[t] != NONE) return 0f
    val material = materialAt(s, t)
    val mineral = maxOf(effective(s, material, Deposit.COAL, t), effective(s, material, Deposit.OIL, t))
    return maxOf(material.fuel, WorldRates.FUEL_PER_COAL_OR_OIL * mineral, woodAt(s, t) / 10)
}

/** Poison of the ground, from 0 to 10. The poison of water and air is not in it. */
fun poisonAt(s: SimState, t: TileIndex): Float {
    val material = materialAt(s, t)
    val poison = material.poison +
        s.world.taint[t] / 10f +
        WorldRates.POISON_PER_URANIUM * effective(s, material, Deposit.URANIUM, t) +
        WorldRates.POISON_PER_LEAD * effective(s, material, Deposit.LEAD, t)
    return minOf(10f, poison)
}

/**
 * How well plants grow here, from 0 to 1.6 (spec 2.9). On water it is the figure for water plants; land beside salt water gets
 * half of it (spec 2.3). Each species still applies its own warmth and, for dry scrub, its own wetness.
 */
fun growthFactor(s: SimState, t: TileIndex): Float {
    val world = s.world
    val water = world.water[t].toInt() and 0xFF
    val fertility: Float
    val wet: Float
    if (water != 0) {
        fertility = checkNotNull(world.body(water)) { "no water body $water" }.nourishment / 10
        wet = 1f
    } else {
        fertility = materialAt(s, t).fertility / 10
        wet = minOf(1f, world.moisture[t] / WorldRates.GROWTH_WET)
    }
    val co2 = world.air.carbonDioxide
    val carbon = if (co2 < WorldRates.LEAST_CARBON_DIOXIDE) {
        0f
    } else {
        minOf(WorldRates.CARBON_CAP, WorldRates.CARBON_BASE + WorldRates.CARBON_GAIN * co2)
    }
    val tired = 1 - WorldRates.GROWTH_TIRED * world.fatigue[t] / 100
    var growth = fertility * (1 - poisonAt(s, t) / 10) * (1 - world.air.poison / 10) * wet * carbon * tired
    if (water == 0 && besideSaltWater(s, t)) growth *= WorldRates.SALT_SHORE_GROWTH
    return growth.coerceIn(0f, WorldRates.MAX_GROWTH)
}

/** Warmth of a tile today, from 0 to 10 (spec 2.4). */
fun effectiveWarmth(s: SimState, t: TileIndex): Float = warmthOfRow(s, t / s.world.side)

fun waterHarm(b: WaterBody): Float = (
    WorldRates.HARM_PER_POISON * b.poison +
        WorldRates.HARM_PER_ACID * maxOf(0f, b.acid - WorldRates.HARMLESS_ACID) +
        WorldRates.HARM_PER_SALT * maxOf(0f, b.salt - WorldRates.HARMLESS_SALT)
    ).coerceIn(0f, 1f)

/**
 * Sets the tile on fire (spec 2.8) and notes whether a person did it: [byPerson] is for a person's `lightFire` or arson only,
 * not for lightning or the player. False, with nothing changed, if it cannot burn or burns already.
 */
fun ignite(s: SimState, t: TileIndex, byPerson: Boolean): Boolean {
    if (s.world.fireDays[t] != NONE || !canBurn(s, t)) return false
    val days = 1 + (fuelAt(s, t) / WorldRates.FUEL_PER_DAY_OF_FIRE).toInt()
    s.world.fireDays[t] = minOf(WorldRates.MAX_FIRE_DAYS, days).toByte()
    s.world.litByPerson[t] = if (byPerson) 1 else 0
    return true
}

/** The zero of the byte arrays of the map. */
internal const val NONE: Byte = 0

internal fun materialAt(s: SimState, t: TileIndex): Material = s.world.materials[s.world.material[t].toInt() and 0xFF]

/** What is left of a deposit of [material] on this tile. */
internal fun effective(s: SimState, material: Material, deposit: Deposit, t: TileIndex): Float =
    material.deposits[deposit.ordinal] * (1 - s.world.mined[t] / 100f)

/** Wood standing on the tile, from 0 to 100. */
internal fun woodAt(s: SimState, t: TileIndex): Float {
    var wood = 0f
    val first = t * Limits.MAX_PLANT_SPECIES
    for (i in s.plantSpecies.indices) {
        val species = s.plantSpecies[i]
        wood += s.plants[first + species.id] * species.woody / 10
    }
    return minOf(100f, wood)
}

internal fun warmthOfRow(s: SimState, y: Int): Float {
    val world = s.world
    val day = s.tick % Limits.DAYS_PER_YEAR
    val angle = 2 * StrictMath.PI * (day - WorldRates.SPRING_DAY) / Limits.DAYS_PER_YEAR
    val season = WorldRates.SEASON_SWING * StrictMath.sin(angle).toFloat()
    val fromMiddle = StrictMath.abs(2f * y / world.side - 1)
    val warmth = world.air.warmth +
        WorldRates.GREENHOUSE * maxOf(0f, world.air.carbonDioxide - WorldRates.GREENHOUSE_ABOVE) +
        world.latitude * (0.5f - fromMiddle) +
        if (2 * y < world.side) season else -season
    return warmth.coerceIn(0f, 10f)
}

private fun besideSaltWater(s: SimState, t: TileIndex): Boolean {
    val side = s.world.side
    val x = t % side
    val y = t / side
    for (ny in maxOf(0, y - 1)..minOf(side - 1, y + 1)) {
        for (nx in maxOf(0, x - 1)..minOf(side - 1, x + 1)) {
            val water = s.world.water[ny * side + nx].toInt() and 0xFF
            if (water != 0 && checkNotNull(s.world.body(water)).salt >= WorldRates.SALT_WATER) return true
        }
    }
    return false
}
