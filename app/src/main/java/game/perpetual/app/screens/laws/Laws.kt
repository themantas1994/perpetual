package game.perpetual.app.screens.laws

import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

enum class AirValue {
    OXYGEN,
    CARBON_DIOXIDE,
    POISON,
    WARMTH,
    RAIN,
    ;

    fun of(air: Air): Float = when (this) {
        OXYGEN -> air.oxygen
        CARBON_DIOXIDE -> air.carbonDioxide
        POISON -> air.poison
        WARMTH -> air.warmth
        RAIN -> air.rain
    }

    fun patch(value: Float): AirPatch = AirPatch(
        oxygen = value.takeIf { this == OXYGEN },
        carbonDioxide = value.takeIf { this == CARBON_DIOXIDE },
        poison = value.takeIf { this == POISON },
        warmth = value.takeIf { this == WARMTH },
        rain = value.takeIf { this == RAIN },
    )
}

/** What an air value does now. */
enum class AirNote { NO_BREATH, NO_FIRE, FIRE, NO_PLANTS, PLANTS, GREENHOUSE, CLEAN, POISONED, FREEZING, WARM, NO_RAIN, DRY, FLOODS }

// The limits of spec 2.4 to 2.8
fun airNote(which: AirValue, value: Float): AirNote = when (which) {
    AirValue.OXYGEN -> if (value < 3f) {
        AirNote.NO_BREATH
    } else if (value < 5f) {
        AirNote.NO_FIRE
    } else {
        AirNote.FIRE
    }

    AirValue.CARBON_DIOXIDE -> if (value < 0.5f) {
        AirNote.NO_PLANTS
    } else if (value <= 5f) {
        AirNote.PLANTS
    } else {
        AirNote.GREENHOUSE
    }

    AirValue.POISON -> if (value <= 0f) AirNote.CLEAN else AirNote.POISONED

    AirValue.WARMTH -> if (value < 4.3f) AirNote.FREEZING else AirNote.WARM

    AirValue.RAIN -> if (value <= 0f) {
        AirNote.NO_RAIN
    } else if (value <= 4f) {
        AirNote.DRY
    } else {
        AirNote.FLOODS
    }
}

fun celsius(warmth: Float): Int = (-30 + 7 * warmth).roundToInt()

fun parseColour(text: String): Int? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6 || !hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return 0xFF000000.toInt() or hex.toInt(16)
}

fun colourText(colour: Int): String = "#" + (colour and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

private val NEW_COLOUR = colourText(0xFF808080.toInt())

data class MaterialDraft(
    val id: Int,
    val name: String,
    val colour: String,
    val hardness: Float,
    val edge: Float,
    val fertility: Float,
    val poison: Float,
    val fuel: Float,
    val deposits: List<Float>,
) {
    /** Null if the colour cannot be read. The rest is for the simulation to refuse. */
    fun build(): Material? = parseColour(colour)?.let {
        Material(id, name, it, hardness, edge, fertility, poison, fuel, deposits.toFloatArray())
    }
}

fun draftOf(m: Material?): MaterialDraft = if (m == null) {
    MaterialDraft(-1, "", NEW_COLOUR, 2f, 0f, 5f, 0f, 0f, List(Deposit.entries.size) { 0f })
} else {
    MaterialDraft(m.id, m.name, colourText(m.colour), m.hardness, m.edge, m.fertility, m.poison, m.fuel, m.deposits.toList())
}

data class WaterDraft(
    val id: Int,
    val name: String,
    val kind: WaterKind,
    val salt: Float,
    val poison: Float,
    val acid: Float,
    val nourishment: Float,
) {
    fun build() = WaterBody(id, name, kind, salt, poison, acid, nourishment)
}

fun draftOf(b: WaterBody) = WaterDraft(b.id, b.name, b.kind, b.salt, b.poison, b.acid, b.nourishment)

// Warmth 2 to 9, breathing from 3, poison and salt up to 3
private val NEW_TOLERANCE = listOf(2f, 9f, 3f, 3f, 3f)

data class PlantDraft(
    val id: Int,
    val name: String,
    val colour: String,
    val growth: Float,
    val woody: Float,
    val fibre: Float,
    val edible: Float,
    val sap: Float,
    val habitat: Habitat,
    /** By [Tol] ordinal. */
    val tolerance: List<Float>,
    val alive: Boolean,
) {
    fun build(): PlantSpecies? = parseColour(colour)?.let {
        PlantSpecies(id, name, it, growth, woody, fibre, edible, sap, habitat, tolerance.toFloatArray(), alive)
    }
}

fun draftOf(p: PlantSpecies?): PlantDraft = if (p == null) {
    PlantDraft(-1, "", NEW_COLOUR, 0.1f, 0f, 0f, 3f, 0f, Habitat.LAND, NEW_TOLERANCE, false)
} else {
    PlantDraft(p.id, p.name, colourText(p.colour), p.growth, p.woody, p.fibre, p.edible, p.sap, p.habitat, p.tolerance.toList(), p.alive)
}

data class AnimalDraft(
    val id: Int,
    val name: String,
    val colour: String,
    val eatsPlants: Set<Int>,
    val eatsAnimals: Set<Int>,
    val size: Float,
    val temper: Float,
    val speed: Int,
    val litter: Int,
    val gestationDays: Int,
    val matureDays: Int,
    val lifespanDays: Int,
    val habitat: Habitat,
    val flies: Boolean,
    val capShare: Float,
    val tolerance: List<Float>,
    val alive: Boolean,
) {
    fun build(): AnimalSpecies? = parseColour(colour)?.let {
        AnimalSpecies(
            id, name, it, eatsPlants.sorted().toIntArray(), eatsAnimals.sorted().toIntArray(), size, temper, speed, litter,
            gestationDays, matureDays, lifespanDays, habitat, flies, capShare, tolerance.toFloatArray(), alive,
        )
    }
}

fun draftOf(a: AnimalSpecies?): AnimalDraft = if (a == null) {
    // A new species gets 3 % of the animals (spec 3.4)
    AnimalDraft(
        -1, "", NEW_COLOUR, emptySet(), emptySet(), 3f, 5f, 4, 2, 100, 300, 10 * 365, Habitat.LAND, false, 0.03f,
        NEW_TOLERANCE, false,
    )
} else {
    AnimalDraft(
        a.id, a.name, colourText(a.colour), a.eatsPlants.toSet(), a.eatsAnimals.toSet(), a.size, a.temper, a.speed, a.litter,
        a.gestationDays, a.matureDays, a.lifespanDays, a.habitat, a.flies, a.capShare, a.tolerance.toList(), a.alive,
    )
}

/** A copy of what the screens show of the world. */
class LawsData(
    val airBase: Air,
    val air: Air,
    val materials: List<MaterialDraft>,
    val bodies: List<WaterDraft>,
    val plants: List<PlantDraft>,
    val animals: List<AnimalDraft>,
)

/** Null if the world cannot be read. */
suspend fun readLaws(session: SimSession): LawsData? = try {
    session.query { s, _ ->
        LawsData(
            s.world.airBase,
            s.world.air,
            s.world.materials.map { draftOf(it) },
            s.world.bodies.map { draftOf(it) },
            s.plantSpecies.map { draftOf(it) },
            s.animalSpecies.map { draftOf(it) },
        )
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
