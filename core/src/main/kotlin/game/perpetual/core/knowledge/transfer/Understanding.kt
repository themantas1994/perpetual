package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState

/** How well those who speak [speaks] follow those who speak [heard]: the best over the pairs, 0.2 if there is none (spec 4.16). */
internal fun understanding(s: SimState, speaks: IntArray, heard: IntArray): Float {
    var best = KnowledgeRates.LEAST_UNDERSTANDING
    for (a in speaks) for (b in heard) best = maxOf(best, between(s, a, b))
    return best
}

/** The understanding between two languages. Those of one root are apart since the first of them went its own way. */
internal fun between(s: SimState, a: Int, b: Int): Float {
    if (a < 0 || b < 0) return KnowledgeRates.LEAST_UNDERSTANDING
    if (a == b) return 1f
    var x = a
    var partedA = Int.MAX_VALUE
    while (x >= 0) {
        var y = b
        var partedB = Int.MAX_VALUE
        while (y >= 0) {
            if (y == x) {
                val years = (s.tick - minOf(partedA, partedB)).toFloat() / Limits.DAYS_PER_YEAR
                return maxOf(KnowledgeRates.LEAST_UNDERSTANDING, 1 - years / KnowledgeRates.ONE_ROOT_YEARS)
            }
            val language = language(s, y) ?: break
            partedB = language.splitTick
            y = language.parent
        }
        val language = language(s, x) ?: break
        partedA = language.splitTick
        x = language.parent
    }
    return KnowledgeRates.LEAST_UNDERSTANDING
}

/** `SimState.languages` is in the order of the ids: a new language gets the next one and goes last. */
private fun language(s: SimState, id: Int): Language? {
    var low = 0
    var high = s.languages.size - 1
    while (low <= high) {
        val middle = (low + high) / 2
        val found = s.languages[middle]
        if (found.id == id) return found
        if (found.id < id) low = middle + 1 else high = middle - 1
    }
    return null
}

/** What the person in [slot] speaks. Asking boxes their id, so this is asked only when the answer matters. */
internal fun languagesOf(s: SimState, slot: Int): IntArray = s.minds[s.humans.id[slot]]?.languages ?: NO_LANGUAGES

private val NO_LANGUAGES = IntArray(0)
