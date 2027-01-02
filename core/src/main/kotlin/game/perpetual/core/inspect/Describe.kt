package game.perpetual.core.inspect

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.effective
import game.perpetual.core.world.fuelAt
import game.perpetual.core.world.materialAt
import game.perpetual.core.world.poisonAt

/**
 * What the inspector shows of [ref]. It changes nothing and draws no random numbers, so a session may call it at any time.
 * Anything that is not there, or an id that nothing has, gives a view that is `gone` and has no sections.
 *
 * No sentences are made here. Section names and row labels are string keys. A value is a key or a number where its label says so
 * (the app's `InspectorText` knows which); everywhere else it is a name from the world. A value or a bar's label that starts
 * with `node:`, `action:`, `instinct:` or `phenomenon:` names one of those by its id.
 */
fun describe(s: SimState, ref: Ref): InspectView = when (ref) {
    is Ref.Tile -> if (ref.index in 0 until s.world.tiles) describeTile(s, ref) else null
    is Ref.Human -> describeHuman(s, ref)
    is Ref.Animal -> describeAnimal(s, ref)
    is Ref.Settlement -> describeSettlement(s, ref)
    is Ref.Record -> describeRecord(s, ref)
    is Ref.Soul -> describeSoul(s, ref)
} ?: InspectView(ref, "", emptyList(), gone = true)

/** What a tap on a tile opens (spec 10.6): the only person or animal there, and the tile itself if there are none or several. */
fun tapped(s: SimState, t: TileIndex): Ref {
    var found: Ref = Ref.Tile(t)
    var count = 0
    for (slot in 0 until s.humans.count) {
        if (s.humans.tile[slot] != t) continue
        found = Ref.Human(s.humans.id[slot])
        count++
    }
    for (slot in 0 until s.animals.count) {
        if (s.animals.tile[slot] != t) continue
        found = Ref.Animal(s.animals.id[slot])
        count++
    }
    return if (count == 1) found else Ref.Tile(t)
}

/** The title is the name of the water body, or of the material on dry land. */
private fun describeTile(s: SimState, ref: Ref.Tile): InspectView {
    val t = ref.index
    val id = s.world.water[t].toInt() and 0xFF
    val water = if (id == 0) null else checkNotNull(s.world.body(id)) { "no water body $id" }
    val sections = ArrayList<Pair<String, List<Row>>>()

    fun section(key: String, rows: List<Row>) {
        if (rows.isNotEmpty()) sections += key to rows
    }

    // Who is there comes first, so that a crowded tile shows them at once
    section("people", people(s, t))
    section("animals", animals(s, t))
    if (water != null) {
        section(
            "water",
            listOf(
                Row.Value("body", water.name),
                Row.Value("flow", key(water.kind)),
                Row.Bar("salt", water.salt, PROPERTY),
                Row.Bar("poison", water.poison, PROPERTY),
                Row.Bar("acid", water.acid, PROPERTY),
                Row.Bar("nourishment", water.nourishment, PROPERTY),
            ),
        )
    }
    section("land", land(s, t))
    section("deposits", deposits(s, t))
    if (water == null) section("ground", ground(s, t))
    section("site", site(s, t))
    section("settlement", settlements(s, t))
    section("plants", plants(s, t))
    section("records", records(s, t))
    return InspectView(ref, water?.name ?: materialAt(s, t).name, sections, gone = false)
}

/** The material, which water keeps under it. Poison and fuel are what this tile has now, not what its material starts with. */
private fun land(s: SimState, t: TileIndex): List<Row> {
    val material = materialAt(s, t)
    return listOf(
        Row.Value("material", material.name),
        Row.Bar("hardness", material.hardness, PROPERTY),
        Row.Bar("edge", material.edge, PROPERTY),
        Row.Bar("fertility", material.fertility, PROPERTY),
        Row.Bar("poison", poisonAt(s, t), PROPERTY),
        Row.Bar("fuel", fuelAt(s, t), PROPERTY),
    )
}

/** What is left of each deposit the material has, then the percent already taken. */
private fun deposits(s: SimState, t: TileIndex): List<Row> {
    val material = materialAt(s, t)
    val rows = ArrayList<Row>()
    for (deposit in Deposit.entries) {
        if (material.deposits[deposit.ordinal] > 0) rows += Row.Bar(key(deposit), effective(s, material, deposit, t), PROPERTY)
    }
    val mined = s.world.mined[t].toInt()
    if (rows.isNotEmpty() && mined > 0) rows += Row.Value("mined", mined.toString())
    return rows
}

private fun ground(s: SimState, t: TileIndex): List<Row> = listOf(
    Row.Bar("moisture", s.world.moisture[t].toFloat(), PERCENT),
    Row.Bar("fatigue", s.world.fatigue[t].toFloat(), PERCENT),
    Row.Bar("pollution", s.world.taint[t].toFloat(), PERCENT),
)

private fun site(s: SimState, t: TileIndex): List<Row> {
    val type = SiteType.entries[s.world.siteType[t].toInt()]
    if (type == SiteType.NONE) return listOf(Row.Value("site", key(type)))
    return listOf(
        Row.Value("site", key(type)),
        Row.Value("level", s.world.siteLevel[t].toString()),
        Row.Bar("condition", s.world.siteCondition[t].toFloat(), PERCENT),
    )
}

private fun plants(s: SimState, t: TileIndex): List<Row> {
    val rows = ArrayList<Row>()
    for (species in s.plantSpecies) {
        val biomass = s.plants[t * Limits.MAX_PLANT_SPECIES + species.id].toInt()
        if (biomass == 0) continue
        rows += Row.Value("plant", species.name)
        rows += Row.Bar("biomass", biomass.toFloat(), PERCENT)
    }
    return rows
}

private fun records(s: SimState, t: TileIndex): List<Row> {
    val rows = ArrayList<Row>()
    for (record in s.records) {
        if (record.tile != t) continue
        rows += Row.Value("record", nodeKey(s, record.node))
        rows += Row.Value("writtenOn", key(record.material))
        rows += Row.Bar("condition", record.condition, PERCENT)
        rows += Row.Link("openRecord", Ref.Record(record.id))
    }
    return rows
}

private fun settlements(s: SimState, t: TileIndex): List<Row> =
    s.settlements.filter { it.home == t }.map { Row.Link("settlement", Ref.Settlement(it.id), it.name) }

/** By id, because the order of the slots changes when someone dies. */
private fun people(s: SimState, t: TileIndex): List<Row> {
    val humans = s.humans
    return (0 until humans.count)
        .filter { humans.tile[it] == t }
        .sortedBy { humans.id[it] }
        .map { Row.Link("person", Ref.Human(humans.id[it]), humans.name[it].orEmpty()) }
}

private fun animals(s: SimState, t: TileIndex): List<Row> {
    val animals = s.animals
    return (0 until animals.count)
        .filter { animals.tile[it] == t }
        .sortedBy { animals.id[it] }
        .map { Row.Link("animal", Ref.Animal(animals.id[it]), s.animalSpecies[animals.species[it].toInt() and 0xFF].name) }
}
