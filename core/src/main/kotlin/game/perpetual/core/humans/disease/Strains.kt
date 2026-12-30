package game.perpetual.core.humans

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Strain

/** Makes a new strain and returns its slot, or -1 if all 8 are in use. */
fun startStrain(s: SimState, rng: Rng, route: Route? = null): Int {
    val slot = s.strains.indexOfFirst { it == null }
    if (slot < 0) return -1
    val way = route ?: Route.entries[rng.int(Route.entries.size)]
    val spread = between(rng, DiseaseRates.LEAST_SPREAD, DiseaseRates.MOST_SPREAD)
    val lethality = between(rng, DiseaseRates.LEAST_LETHALITY, DiseaseRates.MOST_LETHALITY)
    val days = DiseaseRates.LEAST_DAYS + rng.int(DiseaseRates.MOST_DAYS - DiseaseRates.LEAST_DAYS + 1)
    val years = DiseaseRates.LEAST_IMMUNITY_YEARS + rng.int(DiseaseRates.MOST_IMMUNITY_YEARS - DiseaseRates.LEAST_IMMUNITY_YEARS + 1)
    // Nobody is immune to what has not been there before
    forgetImmunity(s, slot)
    s.strains[slot] = Strain(slot, strainName(s, rng, way), way, spread, lethality, days, years * Limits.DAYS_PER_YEAR, s.tick)
    return slot
}

/** False if the person in this [slot] is immune or already sick, or if there is no such strain. */
fun infect(s: SimState, slot: Int, strain: Int): Boolean {
    val h = s.humans
    if (s.strains.getOrNull(strain) == null) return false
    if (h.infection[slot] >= 0 || h.immuneUntil[slot * STRAINS + strain] > s.tick) return false
    h.infection[slot] = strain.toByte()
    h.infectionDays[slot] = 0
    h.treated[slot] = 0f
    return true
}

internal fun forgetImmunity(s: SimState, strain: Int) {
    for (slot in 0 until s.humans.count) s.humans.immuneUntil[slot * STRAINS + strain] = 0
}

/** [Humans.immuneUntil] has this many values for each person, one for each strain slot. */
internal const val STRAINS = 8

private fun between(rng: Rng, low: Float, high: Float): Float = low + (high - low) * rng.float()

private val SIGNS = listOf("Red", "Grey", "Black", "Yellow", "White", "Night", "Marsh", "Winter", "Summer", "River", "Bitter", "Burning")

private val AILMENTS = mapOf(
    Route.CONTACT to listOf("cough", "fever", "rash"),
    Route.WATER to listOf("flux", "cramps", "gripes"),
    Route.ANIMAL to listOf("pox", "ague", "sweat"),
    Route.FOOD to listOf("sickness", "retching", "colic"),
)

/** A name that no living strain has, such as "Marsh flux". */
private fun strainName(s: SimState, rng: Rng, route: Route): String {
    val ailments = AILMENTS.getValue(route)
    val name = "${SIGNS[rng.int(SIGNS.size)]} ${ailments[rng.int(ailments.size)]}"
    var free = name
    var number = 2
    while (s.strains.any { it?.name == free }) free = "$name ${number++}"
    return free
}
