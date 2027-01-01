package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.SimState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The default species of `species.json` (spec 3.3 and 3.4). */
@Serializable
internal class SpeciesFile(val plants: List<PlantEntry>, val animals: List<AnimalEntry>)

@Serializable
internal class PlantEntry(
    val id: Int,
    val name: String,
    val colour: String,
    val growth: Float,
    val woody: Float,
    val fibre: Float,
    val edible: Float,
    val sap: Float,
    val habitat: Habitat,
    val warmth: List<Float>,
    val oxygenMin: Float,
    val poisonMax: Float,
    val saltMax: Float,
)

/** [start] is how many a new world begins with. */
@Serializable
internal class AnimalEntry(
    val id: Int,
    val name: String,
    val colour: String,
    val eatsPlants: List<Int>,
    val eatsAnimals: List<Int>,
    val size: Float,
    val temper: Float,
    val speed: Int,
    val litter: Int,
    val gestationDays: Int,
    val matureDays: Int,
    val lifespanYears: Int,
    val habitat: Habitat,
    val flies: Boolean,
    val warmth: List<Float>,
    val oxygenMin: Float,
    val poisonMax: Float,
    val saltMax: Float,
    val capShare: Float,
    val start: Int,
)

internal fun loadSpecies(): SpeciesFile {
    val stream = checkNotNull(SpeciesFile::class.java.getResourceAsStream("/species.json")) { "species.json is missing" }
    val text = stream.use { it.readBytes() }.decodeToString()
    return Json.decodeFromString(SpeciesFile.serializer(), text).also(::check)
}

/** Gives a world without species the default ones, as objects of its own that the player may change. It places nothing. */
internal fun addDefaultSpecies(s: SimState) {
    check(s.plantSpecies.isEmpty() && s.animalSpecies.isEmpty()) { "this world has species already" }
    val file = loadSpecies()
    for (p in file.plants) {
        s.plantSpecies += PlantSpecies(
            p.id, p.name, colour(p.colour), p.growth, p.woody, p.fibre, p.edible, p.sap, p.habitat,
            floatArrayOf(p.warmth[0], p.warmth[1], p.oxygenMin, p.poisonMax, p.saltMax),
        )
    }
    for (a in file.animals) {
        s.animalSpecies += AnimalSpecies(
            a.id, a.name, colour(a.colour), a.eatsPlants.toIntArray(), a.eatsAnimals.toIntArray(), a.size, a.temper, a.speed, a.litter,
            a.gestationDays, a.matureDays, a.lifespanYears * Limits.DAYS_PER_YEAR, a.habitat, a.flies, a.capShare,
            floatArrayOf(a.warmth[0], a.warmth[1], a.oxygenMin, a.poisonMax, a.saltMax),
        )
    }
}

private fun colour(text: String): Int = 0xFF000000.toInt() or text.removePrefix("#").toInt(16)

private fun check(file: SpeciesFile) {
    file.plants.forEachIndexed { i, p ->
        require(p.id == i && p.warmth.size == 2) { "plant ${p.name} is wrong in species.json" }
    }
    file.animals.forEachIndexed { i, a ->
        val foodExists = a.eatsPlants.all { it in file.plants.indices } && a.eatsAnimals.all { it in file.animals.indices }
        require(a.id == i && a.warmth.size == 2 && foodExists) { "animal ${a.name} is wrong in species.json" }
    }
}
