package game.perpetual.core.behaviour

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.SpeedGate
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.build

private const val MEMORIES_EACH = 40

/** [towns] settlements on a grid, with homes, food and work for all; the map is that of the speed gate, with the game's tree. */
fun crowd(towns: Int, nodeCount: Int): SimState {
    val gate = SpeedGate.state(people = 0)
    val s = SimState(WorldSpec(1, SpeedGate.SIDE, 0.45f, 2f, 1f, defaultAir, 0, 0), shippedTree)
    s.world.materials += gate.world.materials
    s.world.bodies += gate.world.bodies
    gate.world.water.copyInto(s.world.water)
    gate.world.moisture.copyInto(s.world.moisture)
    s.plantSpecies += gate.plantSpecies
    gate.plants.copyInto(s.plants)
    val rng = createRng(1, Stream.WORLD_GEN)
    val side = s.world.side
    val across = StrictMath.ceil(StrictMath.sqrt(towns.toDouble())).toInt()
    repeat(towns) { i ->
        var home = (i / across * 2 + 1) * side / (2 * across) * side + (i % across * 2 + 1) * side / (2 * across)
        // 4 tiles from one of the rivers
        home += 12 - home % 32
        s.town(home, food = 10_000f / towns * (rng.int(12) + 1)).also { it.stock[Good.TOOLS.ordinal] = 40f * rng.float() }
        repeat(5) { s.build(SiteType.TOWER, home + it * side) }
    }
    val nodes = shippedTree.nodes.sortedBy { it.era }.take(nodeCount)
    repeat(SpeedGate.PEOPLE) { i ->
        val town = s.settlements[i % towns]
        s.person(town.home, town) { slot ->
            val x = (town.home % side + rng.int(11) - 5).coerceIn(0, side - 1)
            val y = (town.home / side + rng.int(11) - 5).coerceIn(0, side - 1)
            if (s.world.water[y * side + x].toInt() == 0) tile[slot] = y * side + x
            sex[slot] = rng.int(2).toByte()
            age(slot, rng.int(70).toFloat())
            for (t in 0 until 8) traits[slot * 8 + t] = rng.float()
            for (node in nodes) learn(slot, node.id, skill = rng.int(100))
            need(slot, Need.HUNGER, rng.float() * 40f)
            if (i % 10 == 0) health[slot] = 60f
        }
        // Things that happened round home, good and bad, some of which keep people away
        val memories = ArrayList<Memory>(MEMORIES_EACH)
        repeat(MEMORIES_EACH) {
            val x = (town.home % side + rng.int(21) - 10).coerceIn(0, side - 1)
            val y = (town.home / side + rng.int(21) - 10).coerceIn(0, side - 1)
            memories += Memory(0, EventKind.INJURY, -1, y * side + x, null, (rng.int(201) - 100).toByte(), 50f)
        }
        s.minds[s.humans.id[s.humans.count - 1]] = Mind(memories, ArrayList(), IntArray(0))
    }
    val deer = s.addAnimalSpecies(size = 5f)
    val wolf = s.addAnimalSpecies(size = 4f)
    s.animalSpecies[wolf].eatsAnimals = intArrayOf(deer)
    repeat(20_000) { s.animals.energy[s.addAnimal(if (it % 16 == 0) wolf else deer, rng.int(s.world.tiles))] = rng.float() * 100f }
    return s
}
