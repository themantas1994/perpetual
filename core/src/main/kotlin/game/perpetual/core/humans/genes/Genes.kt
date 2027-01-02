package game.perpetual.core.humans

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Tol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class Genes(val traits: FloatArray, val looks: FloatArray, val maxAgeYears: Float, val tolerance: FloatArray)

/**
 * Founders: traits and looks, then maximum age, then the four tolerances other than oxygen minimum, which is exactly 3.
 * That is 19 random numbers (spec 4.1), drawn in this order.
 */
fun randomGenes(rng: Rng): Genes {
    val traits = FloatArray(GeneRates.TRAITS) { rng.normal(GeneRates.TRAIT_MEAN, GeneRates.TRAIT_SD).coerceIn(0f, 1f) }
    val looks = FloatArray(GeneRates.LOOKS) { rng.normal(GeneRates.TRAIT_MEAN, GeneRates.TRAIT_SD).coerceIn(0f, 1f) }
    val maxAge = rng.normal(GeneRates.AGE_MEAN, GeneRates.AGE_SD).coerceIn(GeneRates.AGE_MIN, GeneRates.AGE_MAX)
    val tolerance = FloatArray(GeneRates.TOLERANCES) { i ->
        if (i == Tol.OXYGEN_MIN.ordinal) {
            GeneRates.OXYGEN_MIN
        } else {
            GeneRates.TOLERANCE_START[i] + rng.normal(0f, GeneRates.TOLERANCE_FOUNDER_SD)
        }
    }
    return Genes(traits, looks, maxAge, tolerance)
}

/**
 * A child: each trait and look is the parents' average with normal(0, 0.08) added, clamped to 0 to 1; the maximum age is the
 * parents' average with normal(0, 3) added, clamped to 108 to 132; each tolerance is the parents' average with normal(0, 0.05)
 * added and at most 0.2 from that average (spec 3.4), except oxygen minimum, which stays 3.
 */
fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes {
    val traits = FloatArray(GeneRates.TRAITS) { childValue(a.traits[it], b.traits[it], GeneRates.TRAIT_CHILD_SD, rng) }
    val looks = FloatArray(GeneRates.LOOKS) { childValue(a.looks[it], b.looks[it], GeneRates.TRAIT_CHILD_SD, rng) }
    val meanAge = (a.maxAgeYears + b.maxAgeYears) / 2
    val maxAge = (meanAge + rng.normal(0f, GeneRates.AGE_CHILD_SD)).coerceIn(GeneRates.AGE_MIN, GeneRates.AGE_MAX)
    val tolerance = FloatArray(GeneRates.TOLERANCES) { i ->
        if (i == Tol.OXYGEN_MIN.ordinal) {
            GeneRates.OXYGEN_MIN
        } else {
            val average = (a.tolerance[i] + b.tolerance[i]) / 2
            (average + rng.normal(0f, GeneRates.TOLERANCE_CHILD_SD))
                .coerceIn(average - GeneRates.TOLERANCE_CHANGE, average + GeneRates.TOLERANCE_CHANGE)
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

/**
 * A name of two or three syllables. If [taken] says a living person has it, it becomes "<name> of <parent>" when there is a
 * parent, and then "<name> 2", "<name> 3" and so on. The parent is named by the parent's own first name: the text before
 * " of " and without a trailing number, so names do not chain.
 */
fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String = freeName(newName(rng), taken, parent)

/** [base], with what [makeName] adds to it if it is [taken]. */
internal fun freeName(base: String, taken: (String) -> Boolean, parent: String?): String {
    if (!taken(base)) return base
    if (parent != null) {
        val withParent = "$base of ${firstNameOf(parent)}"
        if (!taken(withParent)) return withParent
    }
    var number = 2
    while (taken("$base $number")) number++
    return "$base $number"
}

/** The first name of a name: "Ithbador of Nelara 2" gives "Ithbador". */
private fun firstNameOf(name: String): String = name.substringBefore(" of ").replace(Regex(" \\d+$"), "")

private fun newName(rng: Rng): String {
    val opening = NameParts.openings[rng.int(NameParts.openings.size)]
    val threeSyllables = rng.chance(GeneRates.THREE_SYLLABLE_CHANCE)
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
    require(looks.size == GeneRates.LOOKS) { "six looks, not ${looks.size}" }
    return APPEARANCE.mapIndexed { i, (gene, bands) -> "${gene}_${bands[band(looks[i])]}" }
}

private fun band(value: Float): Int = (value * 3).toInt().coerceIn(0, 2)
