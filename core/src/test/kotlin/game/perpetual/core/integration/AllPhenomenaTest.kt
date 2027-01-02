package game.perpetual.core.integration

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.gameSystems
import game.perpetual.core.engine.growLife
import game.perpetual.core.god.GodHandler
import game.perpetual.core.humans.infect
import game.perpetual.core.humans.startStrain
import game.perpetual.core.knowledge.PhenomenonSigns
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.nature.NatureHandler
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.PaintHandler
import game.perpetual.core.world.generateWorld
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * T-KNO-7 for all 56 phenomena together: one world with a village, run by all systems of the game. The land, the weather, the animals
 * and the people are what the player's commands make them; only what each person works at, and where, is written by the script, which
 * has its turn after `BehaviourSystem` and keeps everyone fed.
 */
class AllPhenomenaTest {
    private val tree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())
    private val s: SimState = generateWorld(
        WorldSpec(1, SIDE, 0.45f, latitude = 4f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), founders = 0, perpetualFounders = 0, blank = true),
        tree,
    ).also { growLife(it) }
    private val people = ArrayList<Int>()
    private lateinit var village: Settlement
    private var milkersStrain = -1

    private val simulation: Simulation = Simulation(
        s,
        gameSystems().flatMap { if (it.name == "behaviour") listOf(it, Script()) else listOf(it) },
        listOf(PaintHandler(), NatureHandler(), GodHandler()),
        PhenomenonSigns(s),
        DistanceResourceIndex(),
        strict = true,
    )

    private fun tile(x: Int, y: Int): TileIndex = y * SIDE + x

    private fun square(x: Int, y: Int, size: Int) = IntArray(size * size) { tile(x + it % size, y + it / size) }

    private fun ok(command: Command): Int = (simulation.apply(command) as CommandResult.Ok).newId

    private fun paint(material: String, vararg tiles: TileIndex) =
        ok(Command.Paint(tiles, s.world.materials.first { it.name == material }.id))

    private fun plants(species: String, biomass: Int, tiles: IntArray) =
        ok(Command.SetPlants(tiles, s.plantSpecies.first { it.name == species }.id, biomass))

    private fun animals(species: String, tile: TileIndex, count: Int) =
        ok(Command.SpawnAnimals(s.animalSpecies.first { it.name == species }.id, tile, count))

    private fun land() {
        val river = ok(Command.CreateWater(WaterBody(-1, "River", WaterKind.RIVER, 0f, 0f, 1f, 6f)))
        ok(Command.PaintWater(IntArray(SIDE * 2) { tile(HOME_X + 3 + it / SIDE, it % SIDE) }, river))
        val sea = ok(Command.CreateWater(WaterBody(-1, "Sea", WaterKind.SEA, 9f, 0f, 1f, 6f)))
        ok(Command.PaintWater(square(100, 60, 6), sea))
        // Everything that work needs, within 5 tiles of home
        paint("Coal seam", tile(HOME_X - 2, HOME_Y), tile(HOME_X - 2, HOME_Y - 1))
        paint("Copper rock", tile(HOME_X - 1, HOME_Y + 1))
        paint("Sand", tile(HOME_X - 1, HOME_Y - 1))
        paint("Gravel", tile(HOME_X + 1, HOME_Y + 1))
        paint("Gold quartz", tile(HOME_X + 1, HOME_Y - 1))
        paint("Lodestone rock", tile(HOME_X - 1, HOME_Y))
        paint("Clay", tile(HOME_X + 2, HOME_Y))
        paint("Saltpetre earth", tile(HOME_X, HOME_Y + 1))
        paint("Oil sand", tile(40, 40))
        plants("Sap tree", 90, intArrayOf(tile(HOME_X + 1, HOME_Y), tile(HOME_X + 1, HOME_Y + 2)))
        plants("Broadleaf tree", 90, square(HOME_X - 12, HOME_Y - 12, 8))
        plants("Broadleaf tree", 90, IntArray(40) { tile(HOME_X + 2, 30 + it) })
        // Dry ground with food on it, dry ground beside the sea, and worn-out, dirty and wet ground
        val dry = square(20, 80, 8)
        plants("Root tubers", 90, dry)
        for (t in dry.take(20)) ok(Command.EditTile(t, moisture = 10, hold = true))
        ok(Command.EditTile(tile(99, 62), moisture = 20, hold = true))
        ok(Command.EditTile(tile(110, 110), taint = 60, hold = true))
        plants("Wild grain", 90, square(HOME_X - 20, HOME_Y - 8, 6))
        for (x in 0 until 6) {
            for (t in square(x * 8, 48, 6)) ok(Command.EditSite(t, SiteType.FIELD, level = 3, condition = 100))
        }
        ok(Command.EditTile(tile(0, 48), fatigue = 90, hold = true))
    }

    private fun life() {
        plants("Meadow grass", 90, square(60, 20, 30))
        animals("Wild goat", tile(75, 35), 60)
        animals("Wildfowl", tile(75, 35), 60)
        animals("Small fish", tile(HOME_X + 3, 30), 60)
        repeat(PEOPLE) {
            people += ok(Command.PlaceHuman(tile(HOME_X, HOME_Y), if (it % 2 == 0) Sex.F else Sex.M, 20f, perpetual = false))
        }
        ok(Command.GrantNode(people[FURNACE], tree.node("bellows").index))
        simulation.step()
        village = s.settlements.single()
        for (id in s.animals.id.take(s.animals.count)) {
            if (s.animals.species[s.animals.slotOf(id)].toInt() == 1) ok(Command.EditAnimal(id, AnimalPatch(tameOwner = village.id)))
        }
    }

    /** What the player brings about, on and on. */
    private fun fate(day: Int) {
        when (day % 60) {
            1 -> simulation.apply(Command.Disaster(DisasterKind.FIRE, tile(HOME_X - 18, HOME_Y - 6), 3))
            3 -> simulation.apply(Command.Disaster(DisasterKind.STORM, tile(HOME_X, HOME_Y), 3))
            5 -> simulation.apply(Command.Disaster(DisasterKind.FLOOD, tile(HOME_X + 5, 20), 3))
            7 -> plants("Wild grain", 90, square(HOME_X - 20, HOME_Y - 8, 6))
            9 -> plants("Broadleaf tree", 90, square(HOME_X - 12, HOME_Y - 12, 8))
            11 -> ok(Command.SetAir(AirPatch(rain = if (day % 120 == 11) 9f else 5f)))
        }
    }

    /** Each has one kind of work and a place for it, whatever they chose today. The village has all it needs. */
    private inner class Script : SimSystem {
        private val works = listOf(
            "crack", "cut", "dig", "chop", "drag", "scrape", "fireClay", "smelt", "weave", "makeGlass", "cook", "mine", "milk", "milk",
            "analyse", "observeSmall", "wearHides",
        ).map { Instinct.entries.size + tree.action(it).index }
        private val milking = Instinct.entries.size + tree.action("milk").index

        override val name = "script"

        override fun update(state: SimState, ctx: SimContext) {
            // They found it on their first day
            if (!::village.isInitialized) return
            village.home = tile(HOME_X, HOME_Y)
            village.hearthLit = true
            village.spoiledFood = 50f
            for (good in listOf(Good.FOOD, Good.WOOD, Good.HIDE, Good.COPPER)) village.stock[good.ordinal] = 500f
            state.world.siteType[tile(HOME_X, HOME_Y)] = SiteType.HUT.ordinal.toByte()
            state.world.siteCondition[tile(HOME_X, HOME_Y)] = 100
            if (milkersStrain < 0 || state.strains[milkersStrain] == null) {
                milkersStrain = startStrain(state, ctx.rng(Stream.GOD), Route.ANIMAL)
            }
            val h = state.humans
            for ((i, id) in people.withIndex()) {
                val slot = h.slotOf(id)
                if (slot < 0) continue
                h.settlement[slot] = village.id
                h.home[slot] = tile(HOME_X, HOME_Y)
                h.tile[slot] = tile(HOME_X + if (i % 2 == 0) 1 else 0, HOME_Y + if (i % 2 == 0) 2 else 0)
                h.doing[slot] = works[i % works.size].toShort()
                h.health[slot] = 100f
                h.needs.fill(0f, slot * 5, slot * 5 + 5)
                // The hungry are quick to quarrel
                h.needs[slot * 5 + Need.HUNGER.ordinal] = 80f
                h.traits[slot * 8 + 6] = 1f
                // The animals' illness stays in the village and passes the milkers by
                h.immuneUntil[slot * 8 + milkersStrain] = 0
                if (h.doing[slot].toInt() == milking) {
                    h.infection[slot] = -1
                } else if (i % 3 == 0) {
                    infect(state, slot, milkersStrain)
                }
            }
        }
    }

    @Test
    fun `T-KNO-7 every one of the 56 phenomena shows in one living world`() {
        land()
        life()
        val seen = HashSet<Phenomenon>()
        var day = 0
        while (seen.size < Phenomenon.entries.size && day < DAYS) {
            fate(day++)
            simulation.step()
            for (block in 0 until s.signs.size / 2) {
                for (p in Phenomenon.entries) {
                    if (s.signs[block * 2] shr p.ordinal and 1L ==
                        1L
                    ) {
                        seen += p
                    }
                }
            }
        }
        println("All but ${Phenomenon.entries - seen} of ${Phenomenon.entries.size} phenomena in $day days")
        assertEquals(emptyList<Phenomenon>(), Phenomenon.entries - seen)
    }

    private companion object {
        const val SIDE = 128
        const val HOME_X = 64
        const val HOME_Y = 76
        const val PEOPLE = 120

        /** Who knows `bellows`: the first with `smelt`. */
        const val FURNACE = 7
        const val DAYS = 1_500
    }
}
