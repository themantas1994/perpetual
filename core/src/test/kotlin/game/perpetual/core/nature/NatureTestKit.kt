package game.perpetual.core.nature

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.phenomenonIds
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flow
import game.perpetual.core.world.tile

const val GRASS = 0
const val GRAIN = 1
const val BERRY = 3
const val BROADLEAF = 5
const val PALM = 7
const val SAP_TREE = 8
const val REED = 10
const val SCRUB = 11
const val WEED = 12

const val DEER = 0
const val GOAT = 1
const val CATTLE = 2
const val RABBIT = 5
const val FOWL = 6
const val RAT = 7
const val WOLF = 8
const val CAT = 9
const val BEAR = 10
const val SMALL_FISH = 11
const val LARGE_FISH = 12
const val SHELLFISH = 13

/** The day on which the season passes 0, so that a row has its yearly mean warmth. */
const val SPRING = 80

/** One node, one action: arms. */
val armedTree = TechTree(
    nodes = listOf(
        TechNode(0, "spear", "Spear", 0, IntArray(0), emptyList(), emptyList(), IntArray(0), intArrayOf(0), IntArray(0), true, 6, 0.004f),
    ),
    actions = listOf(ActionDef(0, "fightArmed", Purpose.SAFETY, Mode.ARM, tier = 0, givenBy = 0)),
    phenomena = phenomenonIds,
    version = 2,
)

/** Moist loam in spring with the default species, and no life. */
fun natureState(side: Int = 16, tree: TechTree = fixtureTree, patch: SimState.() -> Unit = {}): SimState = makeState(side, tree) {
    addDefaultSpecies(this)
    tick = SPRING
    world.moisture.fill(60)
    patch()
}

/** A system for worlds in which nobody is armed. */
fun natureSystem() = NatureSystem { _, _, _, _ -> error("asked for the arms of someone who knows none") }

/** Adds a grown wild female that is well and full, and returns her id. */
fun SimState.place(species: Int, tile: TileIndex, patch: Animals.(slot: Int) -> Unit = {}): Int {
    val kind = animalSpecies[species]
    val id = nextId++
    val slot = animals.add(id)
    with(animals) {
        this.species[slot] = species.toByte()
        this.tile[slot] = tile
        bornTick[slot] = tick - kind.matureDays - 1
        energy[slot] = 100f
        health[slot] = 100f
        female[slot] = true
        temper[slot] = kind.temper
        kind.tolerance.copyInto(tolerance, slot * 5)
        patch(slot)
    }
    return id
}

fun SimState.alive(species: Int): Int = (0 until animals.count).count { animals.species[it].toInt() == species && animals.health[it] > 0 }

fun SimState.growAll(species: Int, biomass: Int) {
    for (t in 0 until world.tiles) if (world.water[t] == 0.toByte()) plants[t * 24 + species] = biomass.toByte()
}

/** One lake of the given chemistry over whole rows. */
fun SimState.lake(rows: IntRange, salt: Float = 0f, poison: Float = 0f, acid: Float = 1f): WaterBody {
    val lake = addBody(WaterKind.LAKE, salt, poison, acid, nourishment = 6f)
    for (y in rows) flow(lake, *IntArray(world.side) { tile(it, y) })
    return lake
}

fun SimState.lakeRow(y: Int, salt: Float = 0f, poison: Float = 0f, acid: Float = 1f) = lake(y..y, salt, poison, acid)

/** Plants that neither grow nor shrink while there is room for them, so that a test sees only what is eaten. */
fun SimState.stopGrowth() = plantSpecies.forEach { it.growth = 0f }

/** Days of nature alone. The weather stands still and so does the ground. */
fun SimState.live(days: Int, ctx: FakeContext, system: NatureSystem = natureSystem(), each: () -> Unit = {}) {
    repeat(days) {
        system.update(this, ctx)
        each()
        tick++
    }
}

fun FakeContext.saw(phenomenon: Phenomenon): Boolean = signs.raised.any { it.second == phenomenon.ordinal }
