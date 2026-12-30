package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates
import game.perpetual.core.world.effectiveWarmth

/**
 * The first half of step 6 of spec 2.11: gives a new world its species and seeds plants and animals where they can live. The years
 * of nature that follow are for the caller to run. A blank world gets the species only, for the player to place.
 */
fun seedLife(s: SimState, rng: Rng) {
    addDefaultSpecies(s)
    if (s.spec.blank) return
    val warmth = warmthOn(s, WorldRates.SPRING_DAY)
    for (species in s.plantSpecies) seedPlant(s, rng, species, warmth)
    // A quarter of a year after spring one half of the map is at its warmest and the other at its coldest; then the other way round
    val quarter = Limits.DAYS_PER_YEAR / 4
    val seasons = listOf(warmthOn(s, WorldRates.SPRING_DAY + quarter), warmthOn(s, WorldRates.SPRING_DAY + 3 * quarter))
    val water = DrinkMap().also { it.refresh(s) }
    val file = loadSpecies()
    val size = s.world.tiles / (NatureRates.START_SIDE * NatureRates.START_SIDE).toFloat()
    for (species in s.animalSpecies) {
        seedAnimal(s, rng, species, StrictMath.round(file.animals[species.id].start * size), seasons, water)
    }
}

/** The warmth of each row on this day of the year. In spring it is the mean of the year. */
private fun warmthOn(s: SimState, day: Int): FloatArray {
    val now = s.tick
    s.tick = day
    val warmth = FloatArray(s.world.side) { effectiveWarmth(s, it * s.world.side) }
    s.tick = now
    return warmth
}

private fun seedPlant(s: SimState, rng: Rng, species: PlantSpecies, warmth: FloatArray) {
    for (t in 0 until s.world.tiles) {
        if (!suits(s, species.habitat, t) || !isFertile(s, t) || !bears(s, species.tolerance, species.habitat, t, warmth)) continue
        if (!rng.chance(NatureRates.SEEDED_SHARE)) continue
        val biomass = NatureRates.SEEDED_LEAST + rng.int(NatureRates.SEEDED_MOST - NatureRates.SEEDED_LEAST + 1)
        s.plants[t * Limits.MAX_PLANT_SPECIES + species.id] = biomass.toByte()
    }
}

/** Whether a tile has nothing that harms a plant with this [tolerance] in the middle of the year. */
private fun bears(s: SimState, tolerance: FloatArray, habitat: Habitat, t: TileIndex, warmth: FloatArray): Boolean {
    if (stress(tolerance, 0, warmth[t / s.world.side], s.world.air.oxygen, poisonFor(s, t)) > 0) return false
    return habitat != Habitat.WATER || saltOf(s, t) <= tolerance[SALT_MAX]
}

/**
 * Places [count] animals in groups of both sexes where they have water and no stress all year, or the least stress there is if no
 * place is free of it. Those that live by hunting alone begin beside prey.
 */
private fun seedAnimal(s: SimState, rng: Rng, kind: AnimalSpecies, count: Int, seasons: List<FloatArray>, water: DrinkMap) {
    val stress = FloatArray(s.world.tiles) { if (canSettle(s, kind, it, water)) worstStress(s, kind, it, seasons) else NOWHERE }
    var least = NOWHERE
    for (value in stress) least = minOf(least, value)
    if (least == NOWHERE) return
    val most = least + NatureRates.SEEDED_STRESS
    val good = IntArray(s.world.tiles)
    var tiles = 0
    for (t in 0 until s.world.tiles) if (stress[t] <= most) good[tiles++] = t

    val group = if (kind.eatsAnimals.isEmpty()) NatureRates.GROUP else NatureRates.HUNTER_GROUP
    val prey = if (kind.eatsPlants.isEmpty()) preyOf(s, kind) { stress[it] <= most } else IntArray(0)
    var centre = 0
    for (n in 0 until count) {
        if (n % group == 0) centre = if (prey.isEmpty()) good[rng.int(tiles)] else prey[rng.int(prey.size)]
        placeNear(s, rng, kind, centre, NatureRates.GROUP_RADIUS, female = n % 2 == 0) { stress[it] <= most }
    }
}

private const val NOWHERE = Float.MAX_VALUE

/** Whether the tile is of the right kind, feeds something, and has water that the animal can drink or live in. */
private fun canSettle(s: SimState, kind: AnimalSpecies, t: TileIndex, water: DrinkMap): Boolean {
    if (!suits(s, kind.habitat, t) || !isFertile(s, t)) return false
    if (kind.habitat != Habitat.WATER) return water.salt(t) <= kind.tolerance[SALT_MAX]
    val body = s.world.body(s.world.water[t].toInt() and 0xFF) ?: return false
    return body.acid <= NatureRates.FISH_ACID && body.salt <= kind.tolerance[SALT_MAX]
}

/** The stress of the worst of the [seasons]. */
private fun worstStress(s: SimState, kind: AnimalSpecies, t: TileIndex, seasons: List<FloatArray>): Float {
    val poison = poisonFor(s, t)
    return seasons.maxOf { stress(kind.tolerance, 0, it[t / s.world.side], s.world.air.oxygen, poison) }
}

/** The tiles of the animals that this [kind] eats, one for each, as far as they pass [test]. */
private inline fun preyOf(s: SimState, kind: AnimalSpecies, test: (TileIndex) -> Boolean): IntArray {
    val animals = s.animals
    return (0 until animals.count).filter { animals.species[it].toInt() in kind.eatsAnimals && test(animals.tile[it]) }
        .map { animals.tile[it] }.toIntArray()
}

/**
 * Adds a grown wild animal of this [kind], full and well, on one of the tiles within [radius] of [centre] that pass [test].
 * [centre] has to be one of them, and there has to be room for one more.
 */
internal inline fun placeNear(
    s: SimState,
    rng: Rng,
    kind: AnimalSpecies,
    centre: TileIndex,
    radius: Int,
    female: Boolean,
    test: (TileIndex) -> Boolean,
) {
    var free = 0
    forSquare(s.world.side, centre, radius) { if (test(it)) free++ }
    var left = rng.int(free)
    var tile = centre
    forSquare(s.world.side, centre, radius) { if (test(it) && left-- == 0) tile = it }

    val animals = s.animals
    val slot = animals.add(s.nextId++)
    animals.species[slot] = kind.id.toByte()
    animals.tile[slot] = tile
    // Grown, and with at least half of its life to come, unless it takes longer than that to grow up
    val oldest = maxOf(kind.matureDays, kind.lifespanDays / 2)
    animals.bornTick[slot] = s.tick - kind.matureDays - rng.int(oldest - kind.matureDays + 1)
    animals.energy[slot] = NatureRates.FULL
    animals.health[slot] = NatureRates.FULL
    animals.female[slot] = female
    animals.temper[slot] = kind.temper
    kind.tolerance.copyInto(animals.tolerance, slot * TOLERANCES)
}
