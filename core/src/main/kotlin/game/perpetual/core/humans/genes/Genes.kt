package game.perpetual.core.humans

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Tol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class Genes(val traits: FloatArray, val looks: FloatArray, val maxAgeYears: Float, val tolerance: FloatArray)

/** The numbers of spec 4.1, 4.2 and 3.4 for people. The order of `traits` is `Trait`; of `tolerance`, `Tol`. */
private object GeneRules {
    const val TRAITS = 8
    const val LOOKS = 6
    const val TOLERANCES = 5
    const val TRAIT_MEAN = 0.5f
    const val TRAIT_SD = 0.15f
    const val TRAIT_CHILD_SD = 0.08f
    const val AGE_MEAN = 120f
    const val AGE_SD = 5f
    const val AGE_CHILD_SD = 3f
    const val AGE_MIN = 108f
    const val AGE_MAX = 132f
    const val TOLERANCE_FOUNDER_SD = 0.1f
    const val TOLERANCE_CHILD_SD = 0.05f
    const val TOLERANCE_CHANGE = 0.2f
    const val OXYGEN_MIN = 3f

    /** Warmth minimum, warmth maximum, oxygen minimum, poison maximum and salt maximum of a founder, by `Tol` order. */
    val TOLERANCE_START = floatArrayOf(3.5f, 8.5f, OXYGEN_MIN, 3f, 3f)
}

/** Founders: traits and looks are normal(0.5, 0.15) clamped to 0 to 1; the rest as spec 4.2. Draws happen in a fixed order. */
fun randomGenes(rng: Rng): Genes {
    val traits = FloatArray(GeneRules.TRAITS) { rng.normal(GeneRules.TRAIT_MEAN, GeneRules.TRAIT_SD).coerceIn(0f, 1f) }
    val looks = FloatArray(GeneRules.LOOKS) { rng.normal(GeneRules.TRAIT_MEAN, GeneRules.TRAIT_SD).coerceIn(0f, 1f) }
    val maxAge = rng.normal(GeneRules.AGE_MEAN, GeneRules.AGE_SD).coerceIn(GeneRules.AGE_MIN, GeneRules.AGE_MAX)
    val tolerance = FloatArray(GeneRules.TOLERANCES) { GeneRules.TOLERANCE_START[it] + rng.normal(0f, GeneRules.TOLERANCE_FOUNDER_SD) }
    return Genes(traits, looks, maxAge, tolerance)
}

/**
 * A child: each trait and look is the parents' average with normal(0, 0.08) added, clamped to 0 to 1; the maximum age is the
 * parents' average with normal(0, 3) added, clamped to 108 to 132; each tolerance is the parents' average with normal(0, 0.05)
 * added and at most 0.2 from that average (spec 3.4), except oxygen minimum, which stays 3.
 */
fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes {
    val traits = FloatArray(GeneRules.TRAITS) { childValue(a.traits[it], b.traits[it], GeneRules.TRAIT_CHILD_SD, rng) }
    val looks = FloatArray(GeneRules.LOOKS) { childValue(a.looks[it], b.looks[it], GeneRules.TRAIT_CHILD_SD, rng) }
    val meanAge = (a.maxAgeYears + b.maxAgeYears) / 2
    val maxAge = (meanAge + rng.normal(0f, GeneRules.AGE_CHILD_SD)).coerceIn(GeneRules.AGE_MIN, GeneRules.AGE_MAX)
    val tolerance = FloatArray(GeneRules.TOLERANCES) { i ->
        if (i == Tol.OXYGEN_MIN.ordinal) {
            GeneRules.OXYGEN_MIN
        } else {
            val average = (a.tolerance[i] + b.tolerance[i]) / 2
            (average + rng.normal(0f, GeneRules.TOLERANCE_CHILD_SD))
                .coerceIn(average - GeneRules.TOLERANCE_CHANGE, average + GeneRules.TOLERANCE_CHANGE)
        }
    }
    return Genes(traits, looks, maxAge, tolerance)
}

private fun childValue(a: Float, b: Float, sd: Float, rng: Rng): Float = ((a + b) / 2 + rng.normal(0f, sd)).coerceIn(0f, 1f)

/** The syllables of `assets/data/names.json`, which is packed into :core. Read once. */
private object NameParts {
    private val json = Json.parseToJsonElement(readNames()).jsonObject
    val openings: List<String> = syllables("openings")
    val middles: List<String> = syllables("middles")
    val endings: List<String> = syllables("endings")

    private fun readNames(): String =
        checkNotNull(NameParts::class.java.getResource("/names.json")) { "names.json is not packed with :core" }.readText()

    private fun syllables(key: String): List<String> = json.getValue(key).jsonArray.map { it.jsonPrimitive.content }
}

/** Chance that a new name has three syllables instead of two (spec 4.1). */
private const val THREE_SYLLABLE_CHANCE = 0.5f

/**
 * A name of two or three syllables. If [taken] says a living person has it, it becomes "<name> of <parent>" when there is a
 * parent, and then "<name> 2", "<name> 3" and so on.
 */
fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String {
    val base = newName(rng)
    if (!taken(base)) return base
    if (parent != null) {
        val withParent = "$base of $parent"
        if (!taken(withParent)) return withParent
    }
    var number = 2
    while (taken("$base $number")) number++
    return "$base $number"
}

private fun newName(rng: Rng): String {
    val opening = NameParts.openings[rng.int(NameParts.openings.size)]
    val threeSyllables = rng.chance(THREE_SYLLABLE_CHANCE)
    val middle = if (threeSyllables) NameParts.middles[rng.int(NameParts.middles.size)] else ""
    val ending = NameParts.endings[rng.int(NameParts.endings.size)]
    return (opening + middle + ending).replaceFirstChar { it.uppercaseChar() }
}

/** The six looks, in order (skin, hair colour, hair curl, eye colour, height, build), each in one of three bands. */
private val APPEARANCE: List<Pair<String, List<String>>> = listOf(
    "skin" to listOf("pale", "medium", "dark"),
    "hair_colour" to listOf("light", "medium", "dark"),
    "hair_curl" to listOf("straight", "wavy", "curly"),
    "eye_colour" to listOf("blue", "green", "brown"),
    "height" to listOf("short", "average", "tall"),
    "build" to listOf("slight", "average", "stocky"),
)

/** One key per look, such as `height_tall`: the look's name and the band its value falls in (thirds of 0 to 1). */
fun appearanceKeys(looks: FloatArray): List<String> {
    require(looks.size == GeneRules.LOOKS) { "six looks, not ${looks.size}" }
    return APPEARANCE.mapIndexed { i, (gene, bands) -> "${gene}_${bands[band(looks[i])]}" }
}

private fun band(value: Float): Int = (value * 3).toInt().coerceIn(0, 2)
