package game.perpetual.core.inspect

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Tol

private const val TOLERANCES = 5
private const val KNOWN = 6
private const val PLACES = 2
private const val MOST_LEVEL = 10f

/** As many members of a settlement as are listed; the rest are counted. */
private const val MOST_MEMBERS = 200

internal fun describeAnimal(s: SimState, ref: Ref.Animal): InspectView? {
    val animals = s.animals
    val slot = animals.slotOf(ref.id)
    if (slot < 0) return null
    val kind = s.animalSpecies[animals.species[slot].toInt() and 0xFF]
    val about = ArrayList<Row>()
    about += Row.Value("sex", if (animals.female[slot]) "female" else "male")
    about += Row.Value("age", (s.tick - animals.bornTick[slot]).toString())
    about += Row.Link("place", Ref.Tile(animals.tile[slot]))
    val owner = s.settlement(animals.owner[slot])
    about += if (owner == null) Row.Value("owner", "wild") else Row.Link("owner", Ref.Settlement(owner.id), owner.name)
    about += Row.Bar("health", animals.health[slot], PERCENT)
    about += Row.Bar("energy", animals.energy[slot], PERCENT)
    about += Row.Bar("temper", animals.temper[slot], PROPERTY)
    if (animals.dueTick[slot] >= 0) about += Row.Value("pregnancy", maxOf(0, animals.dueTick[slot] - s.tick).toString())
    val limits = Tol.entries.map { Row.Bar(key(it), animals.tolerance[slot * TOLERANCES + it.ordinal], PROPERTY) }
    val diet = kind.eatsPlants.map { Row.Value("eats", s.plantSpecies[it].name) } +
        kind.eatsAnimals.map { Row.Value("eats", s.animalSpecies[it].name) }
    val sections = listOf("about" to about, "limits" to limits, "diet" to diet).filter { it.second.isNotEmpty() }
    return InspectView(ref, kind.name, sections, gone = false)
}

internal fun describeSettlement(s: SimState, ref: Ref.Settlement): InspectView? {
    val town = s.settlement(ref.id) ?: return null
    val h = s.humans
    val members = (0 until h.count).filter { h.settlement[it] == town.id }.sortedBy { h.id[it] }
    val tame = (0 until s.animals.count).count { s.animals.owner[it] == town.id }

    val about = ArrayList<Row>()
    about += Row.Value("founded", town.foundedTick.toString())
    about += Row.Link("place", Ref.Tile(town.home))
    about += Row.Value("members", members.size.toString())
    about += Row.Bar("order", town.order, PERCENT)
    about += Row.Bar("toolLevel", town.toolLevel, MOST_LEVEL)
    about += Row.Value("hearth", if (town.hearthLit) "lit" else "out")
    about += Row.Bar("violence", town.violenceRate * PERCENT, PERCENT)
    if (town.epidemicSince >= 0) about += Row.Value("epidemic", town.epidemicSince.toString())
    if (tame > 0) about += Row.Value("tame", tame.toString())

    val stock = Good.entries.filter { town.stock[it.ordinal] > 0f }
        .map { Row.Value("stock" + key(it).replaceFirstChar(Char::uppercaseChar), town.stock[it.ordinal].toString()) }
    val help = Aid.entries.filter { town.aid[it.ordinal] > 0f }
        .map { Row.Value("aid" + key(it).replaceFirstChar(Char::uppercaseChar), town.aid[it.ordinal].toString()) }
    val founders = town.founders.map { id ->
        val at = h.slotOf(id)
        if (at >= 0) Row.Link("founder", Ref.Human(id), h.name[at].orEmpty()) else null
    }.filterNotNull()
    val listed = ArrayList<Row>()
    for (slot in members.take(MOST_MEMBERS)) listed += Row.Link("member", Ref.Human(h.id[slot]), h.name[slot].orEmpty())
    if (members.size > MOST_MEMBERS) listed += Row.Value("more", (members.size - MOST_MEMBERS).toString())

    val sections = listOf("about" to about, "stock" to stock, "help" to help, "founders" to founders, "members" to listed)
    return InspectView(ref, town.name, sections.filter { it.second.isNotEmpty() }, gone = false)
}

internal fun describeRecord(s: SimState, ref: Ref.Record): InspectView? {
    val record = s.records.firstOrNull { it.id == ref.id } ?: return null
    val about = ArrayList<Row>()
    about += Row.Value("record", nodeKey(s, record.node))
    about += Row.Value("writtenOn", key(record.material))
    about += Row.Bar("condition", record.condition, PERCENT)
    about += Row.Value("written", record.tick.toString())
    about += Row.Link("place", Ref.Tile(record.tile))
    val author = s.humans.slotOf(record.author)
    if (author >= 0) {
        about += Row.Link("author", Ref.Human(record.author), s.humans.name[author].orEmpty())
    }
    return InspectView(ref, s.tree.nodes[record.node].name, listOf("about" to about), gone = false)
}

/** A soul holds its data only between lives; in a body, the body has it, so the view links the body. */
internal fun describeSoul(s: SimState, ref: Ref.Soul): InspectView? {
    val soul = s.souls.firstOrNull { it.id == ref.id } ?: return null
    val h = s.humans
    val about = ArrayList<Row>()
    val queue = s.soulQueue.indexOf(soul.id)
    if (queue >= 0) {
        about += Row.Value("waitingSince", soul.waitingSince.toString())
        about += Row.Value("queue", (queue + 1).toString())
    }
    var body = false
    for (slot in 0 until h.count) {
        if (h.soul[slot] == soul.id) {
            about += Row.Link("body", Ref.Human(h.id[slot]), h.name[slot].orEmpty())
            body = true
        }
        for (i in 0 until PLACES) {
            if (h.unbornSouls[slot * PLACES + i] == soul.id) {
                about += Row.Link("womb", Ref.Human(h.id[slot]), h.name[slot].orEmpty())
            }
        }
    }
    about += Row.Value("pastLives", soul.pastLives.size.toString())

    val sections = ArrayList<Pair<String, List<Row>>>()
    sections += "about" to about
    if (!body) {
        sections += "memories" to memoryRows(soul.id, soul.firstName, soul.memories)
        sections += "skills" to skills(s, soul.known.takeIf { it.size == KNOWN } ?: LongArray(KNOWN), 0, soul.skill, 0)
        sections += "lives" to pastLifeRows(s, soul, soul.id)
    }
    return InspectView(ref, soul.firstName, sections.filter { it.second.isNotEmpty() }, gone = false)
}
