package game.perpetual.app.screens.chronicle

import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import java.util.IdentityHashMap

/** The filters of spec 10.8, and no filter. */
enum class ChronicleFilter { ALL, FIRSTS, PINNED_DEATHS, DISASTERS, LOSSES, PERPETUALS }

/** The births and deaths of one year, which the chronicle does not list one by one. */
class YearTotals(val births: Int, val deaths: Int)

/** A copy of the chronicle: [entries] newest first, [totals] by year from year 1. */
class ChronicleData(val entries: List<SimEvent>, val totals: List<YearTotals>, val pinned: Set<Int>) {
    private val numbers by lazy {
        IdentityHashMap<SimEvent, Int>().also { map -> entries.forEachIndexed { i, e -> map[e] = entries.size - i } }
    }

    /** The earliest kept `JOURNEY` of each mission: every success is kept, so the later ones are no firsts. */
    val firstFlights: Set<SimEvent> by lazy {
        entries.asReversed().filter { it.kind == EventKind.JOURNEY }.distinctBy { it.tag }.toHashSet()
    }

    /** The place of [e] counted from the oldest entry, which stays when newer ones are added: the chronicle only grows. */
    fun keyOf(e: SimEvent): Int = numbers.getValue(e)
}

/** A year and what happened in it. */
class ChronicleYear(val year: Int, val totals: YearTotals?, val entries: List<SimEvent>)

fun readChronicle(s: SimState): ChronicleData = ChronicleData(
    s.chronicle.asReversed().toList(),
    s.years.map { YearTotals(it.births, it.deaths.sum()) },
    s.pins.toHashSet(),
)

fun ChronicleFilter.takes(e: SimEvent, data: ChronicleData): Boolean = when (this) {
    ChronicleFilter.ALL -> true

    // The chronicle keeps a discovery or a gift only the first time (spec 13.4). Foundings are listed apart from firsts (10.8)
    ChronicleFilter.FIRSTS -> e.kind == EventKind.DISCOVERY || e.kind == EventKind.GIFT || e in data.firstFlights

    ChronicleFilter.PINNED_DEATHS -> e.kind == EventKind.DEATH && e.actor in data.pinned

    ChronicleFilter.DISASTERS -> e.kind == EventKind.DISASTER || e.kind == EventKind.EPIDEMIC

    ChronicleFilter.LOSSES ->
        e.kind == EventKind.RECORD_LOST || e.kind == EventKind.KNOWLEDGE_LOST ||
            e.kind == EventKind.KNOWLEDGE_DORMANT || e.kind == EventKind.EXTINCTION || e.kind == EventKind.SETTLEMENT_ENDED ||
            e.kind == EventKind.WORLD_EMPTY

    // A death with a soul has its id in `other`
    ChronicleFilter.PERPETUALS -> e.kind == EventKind.REBIRTH || (e.kind == EventKind.DEATH && e.other >= 0)
}

/**
 * The years to show, newest first. Without a filter a year with only births and deaths is listed too, so that its totals are
 * seen.
 */
fun chronicleYears(data: ChronicleData, filter: ChronicleFilter): List<ChronicleYear> {
    val byYear = data.entries.filter { filter.takes(it, data) }.groupBy { yearOf(it.tick) }
    val years = HashSet(byYear.keys)
    if (filter == ChronicleFilter.ALL) {
        data.totals.forEachIndexed { i, t -> if (t.births > 0 || t.deaths > 0) years += i + 1 }
    }
    return years.sortedDescending().map { ChronicleYear(it, data.totals.getOrNull(it - 1), byYear[it].orEmpty()) }
}

/** Whether [e] is about what [ref] names: where "Gone" in the inspector leads (spec 10.6). */
fun isAbout(e: SimEvent, ref: Ref): Boolean = when (ref) {
    is Ref.Human -> e.actor == ref.id && e.kind != EventKind.EXTINCTION

    is Ref.Soul -> e.other == ref.id && (e.kind == EventKind.DEATH || e.kind == EventKind.REBIRTH)

    is Ref.Record -> e.kind == EventKind.RECORD_LOST && e.other == ref.id

    is Ref.Settlement ->
        e.other == ref.id &&
            (e.kind == EventKind.SETTLEMENT_ENDED || e.kind == EventKind.SETTLEMENT_FOUNDED || e.kind == EventKind.EPIDEMIC)

    is Ref.Animal, is Ref.Tile -> false
}
