package game.perpetual.core.inspect

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.humans.appearanceKeys

private const val LOOKS = 6
private const val NEEDS = 5
private const val TRAITS = 8
private const val TOLERANCES = 5

/** Values of `Humans.known` for one person. */
private const val KNOWN = 6
private const val MOST_CLOTHING = 3f

/** The memories of a life that are shown with it (spec 7.6). */
private const val NOTABLE = 3

private val LOOK_LABELS = listOf("lookSkin", "lookHairColour", "lookHairCurl", "lookEyes", "lookHeight", "lookBuild")

/** What was learned in a life is in these memories of it (spec 7.6). */
private val LEARNING = setOf(EventKind.DISCOVERY, EventKind.LESSON, EventKind.GIFT)

internal fun describeHuman(s: SimState, ref: Ref.Human): InspectView? {
    val slot = s.humans.slotOf(ref.id)
    if (slot < 0) return null
    val sections = ArrayList<Pair<String, List<Row>>>()

    fun section(name: String, rows: List<Row>) {
        if (rows.isNotEmpty()) sections += name to rows
    }

    section("about", about(s, slot))
    section("needs", Need.entries.map { Row.Bar(needKey(it), s.humans.needs[slot * NEEDS + it.ordinal], PERCENT) })
    section("work", work(s, slot))
    section("traits", Trait.entries.map { Row.Bar(key(it), s.humans.traits[slot * TRAITS + it.ordinal] * PERCENT, PERCENT) })
    section("appearance", appearance(s, slot))
    section("limits", limits(s, slot))
    section("memories", memoryRows(ref.id, s.humans.name[slot], s.minds[ref.id]?.memories.orEmpty()))
    section("experience", experience(s, slot))
    section("seen", seen(s.humans.phenomena[slot]))
    section("skills", skills(s, s.humans.known, slot * KNOWN, s.humans.skill, slot * s.tree.nodes.size))
    section("family", family(s, slot))
    section("bonds", bonds(s, ref.id))
    section("lives", lives(s, slot))
    return InspectView(ref, s.humans.name[slot].orEmpty(), sections, gone = false)
}

/** "fatigue" is the wear of the ground, so a person's is "tiredness". */
private fun needKey(need: Need): String = if (need == Need.FATIGUE) "tiredness" else key(need)

private fun about(s: SimState, slot: Int): List<Row> {
    val h = s.humans
    val rows = ArrayList<Row>()
    rows += Row.Value("sex", if (h.sex[slot].toInt() == Sex.F.ordinal) "female" else "male")
    rows += Row.Value("age", (s.tick - h.bornTick[slot]).toString())
    rows += Row.Link("place", Ref.Tile(h.tile[slot]))
    s.settlement(h.settlement[slot])?.let { rows += Row.Link("settlement", Ref.Settlement(it.id), it.name) }
    val soul = h.soul[slot]
    if (soul >= 0) rows += Row.Link("soul", Ref.Soul(soul))
    rows += Row.Bar("health", h.health[slot], PERCENT)
    if (h.wound[slot] > 0f) rows += Row.Bar("wound", h.wound[slot], PERCENT)
    rows += Row.Bar("clothing", h.clothing[slot], MOST_CLOTHING)
    val strain = h.infection[slot].toInt()
    if (strain >= 0) {
        s.strains[strain]?.let { rows += Row.Value("disease", it.name) }
        rows += Row.Value("sickDays", h.infectionDays[slot].toInt().and(0xFF).toString())
    }
    if (h.dueTick[slot] >= 0) rows += Row.Value("pregnancy", maxOf(0, h.dueTick[slot] - s.tick).toString())
    if (h.awayUntil[slot] > s.tick) rows += Row.Value("away", h.awayUntil[slot].toString())
    return rows
}

private fun work(s: SimState, slot: Int): List<Row> {
    val rows = ArrayList<Row>()
    val doing = s.humans.doing[slot].toInt()
    rows += Row.Value("doing", if (doing in 0 until Instinct.entries.size + s.tree.actions.size) deedKey(s, doing) else "nothing")
    val purpose = s.humans.purpose[slot].toInt()
    if (purpose >= 0) rows += Row.Value("purpose", key(Purpose.entries[purpose]))
    return rows
}

private fun appearance(s: SimState, slot: Int): List<Row> = appearanceKeys(s.humans.looks.copyOfRange(slot * LOOKS, (slot + 1) * LOOKS))
    .mapIndexed { i, band -> Row.Value(LOOK_LABELS[i], band) }

private fun limits(s: SimState, slot: Int): List<Row> = buildList {
    add(Row.Value("oldest", s.humans.maxAgeYears[slot].toInt().toString()))
    for (tol in Tol.entries) add(Row.Bar(key(tol), s.humans.tolerance[slot * TOLERANCES + tol.ordinal], PROPERTY))
}

/** Newest first. A memory's actor is the person who remembers; its index is the one that `EditMemory` takes. */
internal fun memoryRows(owner: Int, name: String?, memories: List<Memory>): List<Row> =
    memories.indices.reversed().map { story(owner, name, memories, it) }

private fun story(owner: Int, name: String?, memories: List<Memory>, index: Int): Row.Story {
    val m = memories[index]
    return Row.Story(SimEvent(m.tick, m.kind, owner, m.other, m.tile, m.tag, name, m.otherName), index)
}

/** The counters that have counted something. The two that count years are kept in days. */
private fun experience(s: SimState, slot: Int): List<Row> = Counter.entries.mapNotNull { counter ->
    val stored = s.humans.experience[slot * Counter.entries.size + counter.ordinal].toInt()
    val years = counter == Counter.GROUP_YEARS || counter == Counter.CROWDED_LIVING
    val count = if (years) stored / Limits.DAYS_PER_YEAR else stored
    if (count <= 0) null else Row.Value(key(counter), count.toString())
}

private fun seen(phenomena: Long): List<Row> = Phenomenon.entries
    .filter { phenomena and (1L shl it.ordinal) != 0L }
    .map { Row.Value("seenSign", "phenomenon:" + key(it)) }

/** The nodes known, each with its skill, in the order of the tree. */
internal fun skills(s: SimState, known: LongArray, knownAt: Int, skill: ByteArray, skillAt: Int): List<Row> = s.tree.nodes.indices
    .filter { known[knownAt + it / Long.SIZE_BITS] and (1L shl (it % Long.SIZE_BITS)) != 0L }
    .map { Row.Bar(nodeKey(s, it), skill[skillAt + it].toInt().toFloat(), PERCENT) }

private fun family(s: SimState, slot: Int): List<Row> {
    val h = s.humans
    val id = h.id[slot]
    val rows = ArrayList<Row>()

    fun parent(label: String, parent: Int) {
        if (parent < 0) return
        val at = h.slotOf(parent)
        if (at >= 0) {
            rows += Row.Link(label, Ref.Human(parent), h.name[at].orEmpty())
        } else {
            rows += Row.Value(label + "Gone", nameOfTheDead(s, id, parent))
        }
    }
    parent("mother", h.mother[slot])
    parent("father", h.father[slot])
    for (other in 0 until h.count) {
        if (h.mother[other] == id || h.father[other] == id) {
            rows += Row.Link("child", Ref.Human(h.id[other]), h.name[other].orEmpty())
        }
    }
    return rows
}

/** From what was told of them; empty if nothing was. */
private fun nameOfTheDead(s: SimState, owner: Int, dead: Int): String =
    s.minds[owner]?.memories?.firstNotNullOfOrNull { if (it.other == dead) it.otherName else null }
        ?: s.chronicle.firstNotNullOfOrNull { if (it.actor == dead) it.actorName else null }
        ?: ""

private fun bonds(s: SimState, id: Int): List<Row> {
    val rows = ArrayList<Row>()
    for (bond in s.minds[id]?.bonds.orEmpty()) {
        val at = s.humans.slotOf(bond.other)
        if (at < 0) continue
        rows += Row.Link(bondLabel(bond.kind), Ref.Human(bond.other), s.humans.name[at].orEmpty())
        rows += Row.Value("bondStrength", bond.strength.toInt().toString())
    }
    return rows
}

private fun bondLabel(kind: BondKind): String = "bond" + key(kind).replaceFirstChar(Char::uppercaseChar)

/** One life of a soul: a past one, or the present one, which has no end. */
private class Life(val name: String, val born: Int, val died: Int?, val tile: Int?, val cause: DeathCause?)

/** For a Perpetual, each life with what was learned and the weightiest memories of it (spec 7.6). */
private fun lives(s: SimState, slot: Int): List<Row> {
    val id = s.humans.id[slot]
    val soul = s.souls.firstOrNull { it.id == s.humans.soul[slot] } ?: return emptyList()
    val now = Life(s.humans.name[slot].orEmpty(), s.humans.bornTick[slot], null, null, null)
    return lifeRows(s, past(soul) + now, id, s.minds[id]?.memories.orEmpty())
}

private fun past(soul: Soul): List<Life> = soul.pastLives.map { Life(it.name, it.bornTick, it.diedTick, it.tile, it.cause) }

internal fun pastLifeRows(s: SimState, soul: Soul, owner: Int): List<Row> = lifeRows(s, past(soul), owner, soul.memories)

private fun lifeRows(s: SimState, lives: List<Life>, owner: Int, memories: List<Memory>): List<Row> {
    val rows = ArrayList<Row>()
    val learned = ArrayList<String>()
    for (life in lives) {
        rows += Row.Value("life", life.name)
        rows += Row.Value("born", life.born.toString())
        life.died?.let { rows += Row.Value("died", it.toString()) }
        life.tile?.let { rows += Row.Link("place", Ref.Tile(it)) }
        life.cause?.let { rows += Row.Value("cause", key(it)) }
        val during = memories.indices.filter { memories[it].tick in life.born..(life.died ?: s.tick) }
        for (i in during) {
            val node = memories[i].tag ?: continue
            // A later lesson about it, given or had, is not learning it again
            if (memories[i].kind in LEARNING && node !in learned) {
                learned += node
                rows += Row.Value("learned", "node:$node")
            }
        }
        val name = lives.last().name
        during.sortedByDescending { memories[it].weight }.take(NOTABLE).forEach { rows += story(owner, name, memories, it) }
    }
    return rows
}
