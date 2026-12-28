package game.perpetual.core.save

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.World
import game.perpetual.core.contracts.WorldSpec

// The chunks `SEED`, `WRLD` and `LIFE` of spec 9.7. In each pair the reader takes what the writer puts, in the same order.

private const val MAX_SIDE = 256

/** `SEED`. [headerCrc] ties the header, which has no CRC of its own, to the file: a changed node id would lose what people know. */
internal fun ByteSink.writeSeed(s: SimState, headerCrc: Int) {
    int(headerCrc)
    with(s.spec) {
        long(seed)
        int(side)
        float(seaLevel)
        float(latitude)
        float(richness)
        air(air)
        int(founders)
        int(perpetualFounders)
        bool(blank)
    }
    text(s.name)
    int(s.tick)
    int(s.nextId)
    int(s.unborn)
    ints(s.firstKnown)
}

internal fun ChunkSource.readSeed(ids: IdMatch, headerCrc: Int): SimState {
    if (int() != headerCrc) damaged()
    val seed = long()
    val side = int()
    if (side !in 1..MAX_SIDE) damaged()
    val spec = WorldSpec(seed, side, float(), float(), float(), air(), int(), int(), bool())
    return SimState(spec, ids.tree).also { s ->
        s.name = text()
        s.tick = int()
        s.nextId = int()
        s.unborn = int()
        for (node in ids.nodes) {
            val tick = int()
            if (node >= 0) s.firstKnown[node] = tick
        }
    }
}

/** `WRLD`: the map, with `supply` and `signs`, which belong to it (spec 13.1). */
internal fun ByteSink.writeWorld(s: SimState) {
    val w = s.world
    count(w.materials.size, Limits.MAX_MATERIALS)
    for (m in w.materials) material(m)
    count(w.bodies.size, Limits.MAX_WATER_BODIES)
    for (b in w.bodies) waterBody(b)
    for (column in tileColumns(w)) column(column, w.tiles)
    count(w.storms.size)
    for (storm in w.storms) {
        int(storm.tile)
        int(storm.radius)
        int(storm.daysLeft)
    }
    count(w.holds.size, w.tiles)
    for (hold in w.holds) {
        int(hold.tile)
        optional(hold.moisture)
        optional(hold.fatigue)
        optional(hold.taint)
    }
    air(w.airBase)
    air(w.air)
    int(w.droughtDaysLeft)
    bool(w.windy)
    ints(s.supply)
    longs(s.signs)
}

internal fun ChunkSource.readWorld(s: SimState) {
    val w = s.world
    repeat(count(Limits.MAX_MATERIALS)) { w.materials += material() }
    repeat(count(Limits.MAX_WATER_BODIES)) { w.bodies += waterBody() }
    for (column in tileColumns(w)) column(column, w.tiles)
    repeat(count()) { w.storms += Storm(int(), int(), int()) }
    repeat(count(w.tiles)) { w.holds += TileHold(int(), optional(), optional(), optional()) }
    w.airBase = air()
    w.air = air()
    w.droughtDaysLeft = int()
    w.windy = bool()
    ints(s.supply)
    longs(s.signs)
}

/** The arrays with one entry for each tile, in the order of the file. */
private fun tileColumns(w: World): List<Any> = listOf(
    w.material, w.water, w.mined, w.moisture, w.fireDays, w.floodDays, w.fatigue, w.taint, w.siteType, w.siteLevel, w.siteCondition,
    w.powered, w.carrion, w.carrionDays, w.litByPerson, w.tended,
)

/** `LIFE`: species, plants, animals. */
internal fun ByteSink.writeLife(s: SimState) {
    count(s.plantSpecies.size, Limits.MAX_PLANT_SPECIES)
    for (p in s.plantSpecies) plant(p)
    count(s.animalSpecies.size, Limits.MAX_ANIMAL_SPECIES)
    for (a in s.animalSpecies) animal(a)
    bytes(s.plants)
    floats(s.plantShift)

    val animals = s.animals
    count(animals.count, Limits.MAX_ANIMALS)
    ints(animals.id, animals.count)
    for (column in animalColumns(animals)) column(column, sizeOf(column) / animals.id.size * animals.count)
}

internal fun ChunkSource.readLife(s: SimState) {
    repeat(count(Limits.MAX_PLANT_SPECIES)) { s.plantSpecies += plant() }
    repeat(count(Limits.MAX_ANIMAL_SPECIES)) { s.animalSpecies += animal() }
    bytes(s.plants)
    floats(s.plantShift)

    val animals = s.animals
    val count = count(animals.id.size, atLeast = 4)
    repeat(count) { animals.add(int()) }
    for (column in animalColumns(animals)) column(column, sizeOf(column) / animals.id.size * count)
}

/** Everything about an animal but its id, in the order of the file. */
private fun animalColumns(a: Animals): List<Any> = listOf(
    a.species, a.tile, a.bornTick, a.energy, a.health, a.female, a.dueTick, a.owner, a.temper, a.tolerance, a.unbornTolerance,
    a.restUntil,
)

/** Entries of one of the arrays of a slot table. */
internal fun sizeOf(array: Any): Int = java.lang.reflect.Array.getLength(array)

private fun ByteSink.air(a: Air) {
    float(a.oxygen)
    float(a.carbonDioxide)
    float(a.poison)
    float(a.warmth)
    float(a.rain)
}

private fun ChunkSource.air() = Air(float(), float(), float(), float(), float())

private fun ByteSink.optional(value: Int?) {
    bool(value != null)
    if (value != null) int(value)
}

private fun ChunkSource.optional(): Int? = if (bool()) int() else null

/** An array whose length the contracts fix. One of another length is a fault elsewhere, and saving it would spoil the file. */
internal fun ByteSink.fixed(a: FloatArray, size: Int) {
    require(a.size == size) { "${a.size} values where $size belong" }
    floats(a)
}

internal fun ChunkSource.fixedFloats(size: Int): FloatArray = FloatArray(size).also { floats(it) }

private fun ByteSink.material(m: Material) {
    int(m.id)
    text(m.name)
    int(m.colour)
    float(m.hardness)
    float(m.edge)
    float(m.fertility)
    float(m.poison)
    float(m.fuel)
    fixed(m.deposits, Deposit.entries.size)
}

private fun ChunkSource.material() =
    Material(int(), text(), int(), float(), float(), float(), float(), float(), fixedFloats(Deposit.entries.size))

private fun ByteSink.waterBody(b: WaterBody) {
    int(b.id)
    text(b.name)
    byte(b.kind.ordinal)
    float(b.salt)
    float(b.poison)
    float(b.acid)
    float(b.nourishment)
    int(b.emptyDays)
}

private fun ChunkSource.waterBody() = WaterBody(int(), text(), pick(WaterKind.entries), float(), float(), float(), float(), int())

private fun ByteSink.plant(p: PlantSpecies) {
    int(p.id)
    text(p.name)
    int(p.colour)
    float(p.growth)
    float(p.woody)
    float(p.fibre)
    float(p.edible)
    float(p.sap)
    byte(p.habitat.ordinal)
    fixed(p.tolerance, Tol.entries.size)
    bool(p.alive)
}

private fun ChunkSource.plant() = PlantSpecies(
    int(), text(), int(), float(), float(), float(), float(), float(), pick(Habitat.entries), fixedFloats(Tol.entries.size), bool(),
)

private fun ByteSink.animal(a: AnimalSpecies) {
    int(a.id)
    text(a.name)
    int(a.colour)
    idList(a.eatsPlants)
    idList(a.eatsAnimals)
    float(a.size)
    float(a.temper)
    int(a.speed)
    int(a.litter)
    int(a.gestationDays)
    int(a.matureDays)
    int(a.lifespanDays)
    byte(a.habitat.ordinal)
    bool(a.flies)
    float(a.capShare)
    fixed(a.tolerance, Tol.entries.size)
    bool(a.alive)
}

private fun ChunkSource.animal() = AnimalSpecies(
    int(), text(), int(), idList(), idList(), float(), float(), int(), int(), int(), int(), int(), pick(Habitat.entries), bool(),
    float(), fixedFloats(Tol.entries.size), bool(),
)

internal fun ByteSink.idList(ids: IntArray) {
    count(ids.size, MAX_LIST)
    ints(ids)
}

internal fun ChunkSource.idList(): IntArray = IntArray(count(MAX_LIST, atLeast = 4)).also { ints(it) }
