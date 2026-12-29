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
    val warmth = yearlyWarmth(s)
    for (species in s.plantSpecies) seedPlant(s, rng, species, warmth)
    val water = DrinkMap().also { it.refresh(s) }
    val file = loadSpecies()
    val size = s.world.tiles / (NatureRates.START_SIDE * NatureRates.START_SIDE).toFloat()
    for (species in s.animalSpecies) {
        seedAnimal(s, rng, species, StrictMath.round(file.animals[species.id].start * size), warmth, water)
    }
}

/** The warmth of each row in the middle of its year: that of the day on which the season is neither warm nor cold. */
private fun yearlyWarmth(s: SimState): FloatArray {
    val now = s.tick
    s.tick = WorldRates.SPRING_DAY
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

/** Whether a tile has nothing that harms a species with this [tolerance] in the middle of the year. */
private fun bears(s: SimState, tolerance: FloatArray, habitat: Habitat, t: TileIndex, warmth: FloatArray): Boolean {
    if (stress(tolerance, 0, warmth[t / s.world.side], s.world.air.oxygen, poisonFor(s, t)) > 0) return false
    return habitat != Habitat.WATER || (s.world.body(s.world.water[t].toInt() and 0xFF)?.salt ?: 0f) <= tolerance[SALT_MAX]
}

/** Places [count] animals in groups on the tiles that suit them; none if there is no such tile. */
private fun seedAnimal(s: SimState, rng: Rng, kind: AnimalSpecies, count: Int, warmth: FloatArray, water: DrinkMap) {
    val good = IntArray(s.world.tiles)
    var tiles = 0
    for (t in 0 until s.world.tiles) if (isGood(s, kind, t, warmth, water)) good[tiles++] = t
    if (tiles == 0) return
    var centre = 0
    for (n in 0 until count) {
        if (n % NatureRates.GROUP == 0) {
            centre = good[rng.int(tiles)]
            // Hunters begin where there is something to hunt
            val prey = besidePrey(s, rng, kind)
            if (prey >= 0 && isGood(s, kind, prey, warmth, water)) centre = prey
        }
        placeNear(s, rng, kind, centre, NatureRates.GROUP_RADIUS) { isGood(s, kind, it, warmth, water) }
    }
}

/** The tile of one of the animals that this [kind] eats, -1 if there is none or it eats plants. */
private fun besidePrey(s: SimState, rng: Rng, kind: AnimalSpecies): TileIndex {
    if (kind.eatsPlants.isNotEmpty()) return -1
    var prey = 0
    for (slot in 0 until s.animals.count) if (s.animals.species[slot].toInt() in kind.eatsAnimals) prey++
    if (prey == 0) return -1
    var left = rng.int(prey)
    for (slot in 0 until s.animals.count) {
        if (s.animals.species[slot].toInt() in kind.eatsAnimals && left-- == 0) return s.animals.tile[slot]
    }
    return -1
}

private fun isGood(s: SimState, kind: AnimalSpecies, t: TileIndex, warmth: FloatArray, water: DrinkMap): Boolean {
    if (!suits(s, kind.habitat, t) || !isFertile(s, t) || !bears(s, kind.tolerance, kind.habitat, t, warmth)) return false
    if (kind.habitat != Habitat.WATER) return water.salt(t) <= kind.tolerance[SALT_MAX]
    return (s.world.body(s.world.water[t].toInt() and 0xFF)?.acid ?: 0f) <= NatureRates.FISH_ACID
}

/**
 * Adds a grown wild animal of this [kind], full and well, on one of the tiles within [radius] of [centre] that pass [test].
 * [centre] has to be one of them, and there has to be room for one more.
 */
internal inline fun placeNear(s: SimState, rng: Rng, kind: AnimalSpecies, centre: TileIndex, radius: Int, test: (TileIndex) -> Boolean) {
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
    animals.female[slot] = rng.chance(0.5f)
    animals.temper[slot] = kind.temper
    kind.tolerance.copyInto(animals.tolerance, slot * TOLERANCES)
}
