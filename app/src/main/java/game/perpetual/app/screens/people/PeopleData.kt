package game.perpetual.app.screens.people

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Tick

/** A living person as the list shows them. [skill] is the mean over the nodes they know. */
class PersonRow(
    val id: Int,
    val name: String,
    val years: Int,
    val perpetual: Boolean,
    val pinned: Boolean,
    val sick: Boolean,
    val nodes: Int,
    val skill: Int,
)

/**
 * A Perpetual: living, with [human] their id, or a soul not yet born again, with [human] -1. [formerNames] are the names of its
 * earlier lives that differ from [name].
 */
class PerpetualRow(
    val soul: Int,
    val human: Int,
    val name: String,
    val formerNames: List<String>,
    val years: Int,
    val lives: Int,
    val waitingSince: Tick,
    val onTheWay: Boolean,
    val pinned: Boolean,
) {
    val living: Boolean get() = human >= 0

    /** A soul on the way into a child is not waiting, so `RemoveSoul` would be refused (spec 8.1). */
    val removable: Boolean get() = !living && !onTheWay

    /** What the inspector opens for it. */
    val ref: Ref get() = if (living) Ref.Human(human) else Ref.Soul(soul)
}

/** [people] by name, and the souls that wait for a body, the longest first. */
class PeopleData(val people: List<PersonRow>, val waiting: List<PerpetualRow>)

enum class PeopleSort { NAME, AGE, SKILL, NODES }

enum class PeopleFilter { ALL, PERPETUAL, PINNED, SICK }

fun readPeople(s: SimState): PeopleData {
    val h = s.humans
    val nodes = s.tree.nodes.size
    val pins = s.pins.toHashSet()
    val people = ArrayList<PersonRow>(h.count)
    for (slot in 0 until h.count) {
        var known = 0
        var sum = 0
        for (word in 0 until KNOWN_LONGS) {
            var bits = h.known[slot * KNOWN_LONGS + word]
            while (bits != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and bits - 1
                if (node < nodes) {
                    known++
                    sum += h.skill[slot * nodes + node].toInt()
                }
            }
        }
        people += PersonRow(
            h.id[slot],
            h.name[slot].orEmpty(),
            yearsOld(s.tick, h.bornTick[slot]),
            h.soul[slot] >= 0,
            h.id[slot] in pins,
            h.infection[slot] >= 0,
            known,
            if (known == 0) 0 else sum / known,
        )
    }
    people.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER, PersonRow::name).thenBy(PersonRow::id))
    return PeopleData(people, waitingSouls(s))
}

/** Every Perpetual (spec 10.8): the living by name, then the souls not yet born again. */
fun readPerpetuals(s: SimState): List<PerpetualRow> {
    val h = s.humans
    val pins = s.pins.toHashSet()
    val souls = s.souls.associateBy { it.id }
    val living = ArrayList<PerpetualRow>()
    for (slot in 0 until h.count) {
        val soul = souls[h.soul[slot]] ?: continue
        val name = h.name[slot].orEmpty()
        living += PerpetualRow(
            soul.id,
            h.id[slot],
            name,
            formerNames(soul, name),
            yearsOld(s.tick, h.bornTick[slot]),
            soul.pastLives.size + 1,
            -1,
            onTheWay = false,
            pinned = h.id[slot] in pins,
        )
    }
    living.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER, PerpetualRow::name).thenBy(PerpetualRow::soul))
    return living + waitingSouls(s)
}

/** A soul that is in no born body has the tick it began to wait (spec 7.2). It goes by the name of its last life. */
private fun waitingSouls(s: SimState): List<PerpetualRow> {
    val queued = s.soulQueue.toHashSet()
    return s.souls.filter { it.waitingSince >= 0 }.sortedWith(compareBy(Soul::waitingSince).thenBy(Soul::id)).map { soul ->
        val name = soul.pastLives.lastOrNull()?.name ?: soul.firstName
        PerpetualRow(
            soul.id,
            -1,
            name,
            formerNames(soul, name),
            0,
            soul.pastLives.size,
            soul.waitingSince,
            onTheWay = soul.id !in queued,
            pinned = false,
        )
    }
}

private fun formerNames(soul: Soul, present: String): List<String> =
    (listOf(soul.firstName) + soul.pastLives.map { it.name }).filter { it != present }.distinct()

/** Those whose present name, or any former one, has [query] in it. */
fun searchPerpetuals(rows: List<PerpetualRow>, query: String): List<PerpetualRow> {
    val q = query.trim()
    return rows.filter { row -> row.name.contains(q, ignoreCase = true) || row.formerNames.any { it.contains(q, ignoreCase = true) } }
}

/** The people to show. Age, skill and nodes put the most first. */
fun shownPeople(people: List<PersonRow>, query: String, sort: PeopleSort, filter: PeopleFilter): List<PersonRow> {
    val q = query.trim()
    val found = people.filter { p ->
        p.name.contains(q, ignoreCase = true) && when (filter) {
            PeopleFilter.ALL -> true
            PeopleFilter.PERPETUAL -> p.perpetual
            PeopleFilter.PINNED -> p.pinned
            PeopleFilter.SICK -> p.sick
        }
    }
    return when (sort) {
        PeopleSort.NAME -> found
        PeopleSort.AGE -> found.sortedByDescending { it.years }
        PeopleSort.SKILL -> found.sortedByDescending { it.skill }
        PeopleSort.NODES -> found.sortedByDescending { it.nodes }
    }
}

private fun yearsOld(now: Tick, born: Tick): Int = (now - born) / Limits.DAYS_PER_YEAR

/** Longs of `Humans.known` for one person. */
private const val KNOWN_LONGS = 6
