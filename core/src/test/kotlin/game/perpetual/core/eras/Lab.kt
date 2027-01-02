package game.perpetual.core.eras

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.growLife
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.world.generateWorld

/**
 * The land of the guided run: a blank world with every material, plants, animals and three waters within 5 tiles of home. The stores
 * are filled with every good too, which brings the storable ones within reach of home (spec 2.13). All of it is made and kept up by
 * the player's commands, but for the lit hearth. `power` is not given: only the people can make it.
 *
 * A river 2 wide runs beside home, which can be bridged. A water 6 wide further west has no bridge, so that crossing it takes a boat.
 */
internal class Lab(tree: TechTree) {
    val state: SimState = generateWorld(
        WorldSpec(SEED, SIDE, 0.45f, latitude = 4f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), founders = 0, perpetualFounders = 0, blank = true),
        tree,
    ).also { growLife(it) }

    /** The game's own, with nothing added to it. It stops at a value out of range. */
    val simulation: Simulation = newSimulation(state, strict = true)

    /** Where the village is: at first where the people are placed, until they have founded it and [furnish] is called. */
    var home: TileIndex = tile(HOME_X, HOME_Y)
        private set

    /** One tile of each material, by material. */
    var quarry: IntArray = IntArray(0)
        private set

    /** Land near home with nothing painted on it, where plants can stand. */
    private var garden = IntArray(0)

    init {
        val river = ok(Command.CreateWater(WaterBody(-1, "River", WaterKind.RIVER, 0f, 0f, 1f, 6f)))
        ok(Command.PaintWater(column(HOME_X + 3, 2), river))
        val lake = ok(Command.CreateWater(WaterBody(-1, "Wide water", WaterKind.LAKE, 0f, 0f, 1f, 6f)))
        ok(Command.PaintWater(column(WIDE_X, WIDE), lake))
        val sea = ok(Command.CreateWater(WaterBody(-1, "Sea", WaterKind.SEA, 9f, 0f, 1f, 6f)))
        ok(Command.PaintWater(square(HOME_X - 5, HOME_Y + 3, 3), sea))
    }

    /** Lays every material within reach of [at], where the people have made their home. */
    fun furnish(at: TileIndex) {
        home = at
        val near = (-REACH..REACH).flatMap { dy -> (-REACH..REACH).map { dx -> dx to dy } }
            .map { (dx, dy) -> tile(at % SIDE + dx, at / SIDE + dy) }
            .filter { it != at && state.world.water[it].toInt() == 0 && state.world.siteType[it].toInt() == SiteType.NONE.ordinal }
        val materials = state.world.materials
        val clay = materials.indexOfFirst { it.name == "Clay" }
        // Clay gives its tag only beside water
        val shore = near.first { t -> intArrayOf(-1, 1, -SIDE, SIDE).any { state.world.water[t + it].toInt() != 0 } }
        val others = near.filter { it != shore }
        // Loam is what lies everywhere else; the rocks stand on the north side of home
        var next = 0
        quarry = IntArray(materials.size) { if (it == clay) shore else others[next++] }
        for (material in materials.indices) ok(Command.Paint(intArrayOf(quarry[material]), material))
        garden = others.drop(next).toIntArray()
        // What boats are made of and fired with, on the bank that the journeys over the wide water start from
        for ((i, name) in BOAT_STUFF.withIndex()) {
            val material = materials.indexOfFirst { it.name == name }
            ok(Command.Paint(intArrayOf(tile(WIDE_X + WIDE + 1 + i, at / SIDE - 1)), material))
        }
    }

    fun tile(x: Int, y: Int): TileIndex = y * SIDE + x

    fun ok(command: Command): Int {
        val result = simulation.apply(command)
        check(result is CommandResult.Ok) { "${command.javaClass.simpleName} was refused: $result" }
        return result.newId
    }

    private fun square(x: Int, y: Int, size: Int) = IntArray(size * size) { tile(x + it % size, y + it / size) }

    private fun column(x: Int, wide: Int) = IntArray(SIDE * wide) { tile(x + it % wide, it / wide) }

    private fun plants(species: String, biomass: Int, tiles: IntArray) =
        ok(Command.SetPlants(tiles, state.plantSpecies.first { it.name == species }.id, biomass))

    /** Something that burns around a far tile, for a fire to flee from. */
    fun scrub(centre: TileIndex) {
        plants("Dry scrub", 90, square(centre % SIDE - 1, centre / SIDE - 1, 3))
    }

    /**
     * Brings back what was used up: plants, animals, and the goods of the settlement. Called every 30 days. [town] is its id, -1
     * before there is one.
     */
    fun tend(town: Int) {
        val sap = state.plantSpecies.first { it.name == "Sap tree" }.id
        ok(Command.SetPlants(intArrayOf(garden[0], garden[1]), sap, 90))
        plants("Broadleaf tree", 90, garden.copyOfRange(2, 11))
        plants("Flax", 90, garden.copyOfRange(11, 15))
        plants("Wild grain", 90, garden.copyOfRange(15, 24))
        keep("Wild goat", garden[24], GOATS)
        keep("Wild cattle", garden[25], CATTLE)
        keep("Wildfowl", garden[26], BIRDS)
        keep("Small fish", tile(HOME_X + 3, home / SIDE), FISH)
        val bank = home / SIDE + 1
        plants("Broadleaf tree", 90, IntArray(3) { tile(WIDE_X + WIDE + 1 + it, bank) })
        plants("Flax", 90, IntArray(3) { tile(WIDE_X + WIDE + 1 + it, bank + 1) })
        if (town < 0) return
        val animals = state.animals
        // The cattle are tamed; the rest stay wild, for the hunters
        val cattle = state.animalSpecies.first { it.name == "Wild cattle" }.id
        for (id in animals.id.copyOf(animals.count)) {
            val slot = animals.slotOf(id)
            if (animals.species[slot].toInt() == cattle && animals.owner[slot] < 0) {
                ok(Command.EditAnimal(id, AnimalPatch(tameOwner = town)))
            }
        }
        stock(town)
        // A hearth is lit by work, and no command lights it: this is written into the state
        state.settlement(town)!!.hearthLit = true
    }

    /** Fills the store of a settlement with every good. */
    fun stock(town: Int) {
        ok(Command.EditSettlement(town, SettlementPatch(stock = Good.entries.associateWith { STOCK })))
    }

    private fun keep(species: String, tile: TileIndex, count: Int) {
        val id = state.animalSpecies.first { it.name == species }.id
        val animals = state.animals
        val there = (0 until animals.count).count { animals.species[it].toInt() == id }
        val wanted = minOf(count - there, Limits.MAX_ANIMALS - animals.count)
        if (wanted > 0) ok(Command.SpawnAnimals(id, tile, wanted))
    }

    companion object {
        const val SEED = 5L
        const val SIDE = 128
        const val HOME_X = 64
        const val HOME_Y = 76
        const val WIDE_X = 40
        const val WIDE = 6

        private const val REACH = 5
        private val BOAT_STUFF = listOf("Coal seam", "Red ironstone", "Copper rock")
        private const val GOATS = 12
        private const val CATTLE = 6
        private const val BIRDS = 6
        private const val FISH = 20
        private const val STOCK = 500f
    }
}
