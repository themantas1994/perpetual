package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader

/** The shipped tech tree. */
internal val realTree: TechTree by lazy {
    TreeLoader.load(checkNotNull(TreeLoader::class.java.getResourceAsStream("/tech-tree.json")).reader().readText())
}

/** Answers for the modules that are not there yet, and notes what was asked of them. */
internal class FakeParts : LifeParts {
    var effect = 2f
    var reach = 5
    val lessons = ArrayList<Pair<Int, Int>>()
    val handled = ArrayList<Int>()
    val met = ArrayList<Pair<Int, Int>>()

    override fun effect(s: SimState, slot: Int, a: ActionDef): Float = effect

    override fun reachOf(s: SimState, slot: Int): Int = reach

    override fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext): Boolean {
        lessons += slot to node
        return true
    }

    override fun handle(s: SimState, slot: Int, tile: Int) {
        handled += tile
    }

    override fun meet(s: SimState, a: Int, b: Int) {
        met += a to b
    }

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = game.perpetual.core.humans.changeBond(s, a, b, by)
}

/** A world of 32 x 32 tiles of moist loam with the real tree, one settlement in the middle and the rules under test. */
internal class Kit(side: Int = 32, seed: Long = 1, keeps: Boolean = true, others: LifeParts? = null) {
    val parts = FakeParts()
    private val tally = Tally(keeps)
    val rules = lifeRules(others ?: parts, tally)
    val s: SimState = makeState(side = side, tree = realTree) {
        world.moisture.fill(50)
        tick = 10
    }
    val ctx: FakeContext = makeContext(seed, s)
    val home: TileIndex = tile(side / 2, side / 2)
    val town: Settlement = town(home)

    fun tile(x: Int, y: Int): TileIndex = y * s.world.side + x

    fun town(at: TileIndex): Settlement {
        val town = Settlement(s.nextId++, "Ford", at, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 0f)
        s.settlements += town
        return town
    }

    fun action(id: String): ActionDef = s.tree.action(id)

    fun rule(id: String): ModeRule = checkNotNull(rules[action(id).mode])

    /** A member of [of] on its home tile who knows these actions. Returns the slot. */
    fun person(vararg actions: String, of: Settlement? = town): Int {
        val id = s.makeHuman { slot ->
            settlement[slot] = of?.id ?: -1
            tile[slot] = of?.home ?: this@Kit.home
        }
        val slot = s.humans.slotOf(id)
        actions.forEach { teach(slot, it) }
        return slot
    }

    fun teach(slot: Int, action: String) = teachNode(slot, action(action).givenBy)

    fun teachNode(slot: Int, node: Int) {
        val at = slot * 6 + node / 64
        s.humans.known[at] = s.humans.known[at] or (1L shl (node % 64))
    }

    fun canStart(slot: Int, id: String): Boolean = rule(id).canStart(s, slot, action(id), ctx)

    fun target(slot: Int, id: String): TileIndex = rule(id).target(s, slot, action(id), ctx)

    /** One person-day of [id] with the effect [e]. */
    fun work(slot: Int, id: String, e: Float = parts.effect) = rule(id).work(s, slot, action(id), e, ctx)

    fun stock(good: Good): Float = town.stock[good.ordinal]

    fun stock(good: Good, amount: Float) {
        town.stock[good.ordinal] = amount
    }

    /** The world was changed by hand in the middle of a day, which no rule does: forget what was found before. */
    fun changed() = tally.forget()

    /** A new day on which the help in force stays as it was set by hand. */
    fun nextDay0() {
        s.tick++
    }

    /** The next day: the help gathered comes into force and counts that last one day are over. */
    fun nextDay() {
        s.tick++
        s.settlements.forEach { it.turnDay(s.tick) }
    }

    fun animalSpecies(size: Float = 5f, temper: Float = 5f, habitat: Habitat = Habitat.LAND): Int {
        val id = s.animalSpecies.size
        s.animalSpecies += AnimalSpecies(
            id, "Beast $id", 0, IntArray(0), IntArray(0), size, temper, 4, 1, 100, 300, 3000, habitat, false, 0.1f,
            floatArrayOf(0f, 10f, 0f, 10f, 10f), true,
        )
        return id
    }

    fun animal(species: Int, at: TileIndex, owner: Int = -1): Int {
        val id = s.nextId++
        val slot = s.animals.add(id)
        s.animals.species[slot] = species.toByte()
        s.animals.tile[slot] = at
        s.animals.health[slot] = 100f
        s.animals.temper[slot] = s.animalSpecies[species].temper
        s.animals.owner[slot] = owner
        return id
    }

    fun plant(edible: Float = 0f, woody: Float = 0f, fibre: Float = 0f): Int {
        val id = s.plantSpecies.size
        s.plantSpecies += PlantSpecies(
            id, "Plant $id", 0, 0.1f, woody, fibre, edible, 0f, Habitat.LAND, floatArrayOf(0f, 10f, 0f, 10f, 10f), true,
        )
        return id
    }

    fun biomass(tile: TileIndex, species: Int): Int = s.plants[tile * 24 + species].toInt()

    fun grow(tile: TileIndex, species: Int, biomass: Int) {
        s.plants[tile * 24 + species] = biomass.toByte()
    }

    /** A material with this [fertility] and [hardness], painted on [tiles]. */
    fun ground(fertility: Float, hardness: Float, vararg tiles: TileIndex): Int {
        val id = s.world.materials.size
        s.world.materials += Material(id, "Rock $id", 0, hardness, 0f, fertility, 0f, 0f, FloatArray(12))
        tiles.forEach { s.world.material[it] = id.toByte() }
        return id
    }

    fun water(tile: TileIndex, salt: Float = 0f, poison: Float = 0f): Int {
        val id = s.world.bodies.size + 1
        s.world.bodies += WaterBody(id, "Water $id", WaterKind.LAKE, salt, poison, 1f, 6f)
        s.world.water[tile] = id.toByte()
        return id
    }
}
