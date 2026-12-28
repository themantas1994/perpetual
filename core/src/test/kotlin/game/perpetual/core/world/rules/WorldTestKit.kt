package game.perpetual.core.world

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext

fun SimState.tile(x: Int, y: Int): TileIndex = y * world.side + x

/** Sets base and current air, so that the daily drift leaves it alone. */
fun SimState.setAir(change: Air.() -> Air) {
    world.airBase = world.airBase.change()
    world.air = world.airBase
}

fun SimState.addMaterial(
    hardness: Float = 2f,
    edge: Float = 0f,
    fertility: Float = 7f,
    poison: Float = 0f,
    fuel: Float = 0f,
    vararg deposits: Pair<Deposit, Float>,
): Int {
    val richness = FloatArray(Deposit.entries.size)
    for ((deposit, value) in deposits) richness[deposit.ordinal] = value
    val id = world.materials.size
    world.materials += Material(id, "Test $id", 0, hardness, edge, fertility, poison, fuel, richness)
    return id
}

fun SimState.paint(material: Int, vararg tiles: TileIndex) = tiles.forEach { world.material[it] = material.toByte() }

fun SimState.fill(material: Int) = world.material.fill(material.toByte())

fun SimState.addBody(
    kind: WaterKind = WaterKind.RIVER,
    salt: Float = 0f,
    poison: Float = 0f,
    acid: Float = 1f,
    nourishment: Float = 5f,
): WaterBody {
    val id = (1..200).first { world.body(it) == null }
    return WaterBody(id, "Water $id", kind, salt, poison, acid, nourishment).also { world.bodies += it }
}

fun SimState.flow(body: WaterBody, vararg tiles: TileIndex) = tiles.forEach { world.water[it] = body.id.toByte() }

/** A whole row of [body]. */
fun SimState.flowRow(body: WaterBody, y: Int) = flow(body, *IntArray(world.side) { tile(it, y) })

fun SimState.addPlant(
    woody: Float = 0f,
    fibre: Float = 0f,
    edible: Float = 0f,
    sap: Float = 0f,
    habitat: Habitat = Habitat.LAND,
    id: Int = plantSpecies.size,
): Int {
    plantSpecies += PlantSpecies(id, "Plant $id", 0, 0.1f, woody, fibre, edible, sap, habitat, FloatArray(5))
    return id
}

fun SimState.grow(species: Int, tile: TileIndex, biomass: Int) {
    plants[tile * 24 + species] = biomass.toByte()
}

fun SimState.biomass(species: Int, tile: TileIndex): Int = plants[tile * 24 + species].toInt()

fun SimState.addAnimalSpecies(
    size: Float = 3f,
    temper: Float = 5f,
    habitat: Habitat = Habitat.LAND,
    flies: Boolean = false,
    id: Int = animalSpecies.size,
): Int {
    animalSpecies += AnimalSpecies(
        id, "Animal $id", 0, IntArray(0), IntArray(0), size, temper, 3, 1, 30, 100, 1000, habitat, flies, 0.1f, FloatArray(5),
    )
    return id
}

fun SimState.addAnimal(species: Int, tile: TileIndex, health: Float = 100f): Int {
    val slot = animals.add(nextId++)
    animals.species[slot] = species.toByte()
    animals.tile[slot] = tile
    animals.health[slot] = health
    animals.temper[slot] = animalSpecies.first { it.id == species }.temper
    return slot
}

fun SimState.build(type: SiteType, tile: TileIndex, condition: Int = 100) {
    world.siteType[tile] = type.ordinal.toByte()
    world.siteLevel[tile] = 3
    world.siteCondition[tile] = condition.toByte()
}

fun SimState.addSettlement(home: TileIndex): Settlement =
    Settlement(nextId++, "Town", home, 0, -1, 0, 0, FloatArray(22), false, 0f, 0f).also { settlements += it }

/** Runs [days] days of the world alone, as `Simulation.step` would. */
fun SimState.pass(days: Int, ctx: FakeContext, system: EnvironmentSystem = EnvironmentSystem(), each: () -> Unit = {}) {
    repeat(days) {
        system.update(this, ctx)
        each()
        tick++
    }
}
