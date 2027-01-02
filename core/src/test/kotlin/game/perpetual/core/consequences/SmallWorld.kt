package game.perpetual.core.consequences

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.knowledge.meetsNeeds
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals

/**
 * One of the two small worlds of a consequence test (spec 12.1 and 12.3): 32 x 32 tiles of loam, the shipped tech tree and the real
 * simulation, which stops at any value out of range. A test builds two of them from one function, whose argument is the one property
 * that differs.
 */
internal class SmallWorld(val s: SimState) {
    val simulation: Simulation = newSimulation(s, strict = true)
    val people = ArrayList<Int>()

    fun tile(x: Int, y: Int): TileIndex = s.tile(x, y)

    fun ok(command: Command): Int {
        val result = simulation.apply(command)
        assertEquals(CommandResult.Ok::class, result::class, "$command: $result")
        return (result as CommandResult.Ok).newId
    }

    fun days(n: Int, each: () -> Unit = {}) = repeat(n) {
        simulation.step()
        each()
    }

    /** Runs until [done], for at most [most] days. Returns the days it took, or null if it never was. */
    fun daysUntil(most: Int, done: () -> Boolean): Int? {
        if (done()) return 0
        for (day in 1..most) {
            simulation.step()
            if (done()) return day
        }
        return null
    }

    // ---- Life

    fun plant(vararg species: Int, biomass: Int = 40, tiles: IntArray = IntArray(s.world.tiles) { it }) =
        species.forEach { ok(Command.SetPlants(tiles, it, biomass)) }

    fun food() = plant(GRAIN, PULSES, BERRY, TUBERS)

    fun animals(species: Int, tile: TileIndex, count: Int = 20) = ok(Command.SpawnAnimals(species, tile, count))

    /** Adults of 25, women and men in turn, on [tile] and the tiles east of it. */
    fun settlers(count: Int, tile: TileIndex) = repeat(count) {
        people += ok(Command.PlaceHuman(tile + it % 3, if (it % 2 == 0) Sex.F else Sex.M, 25f, perpetual = false))
    }

    /** The slots of the first settlers who are still alive. */
    fun living(): List<Int> = people.mapNotNull { id -> s.humans.slotOf(id).takeIf { it >= 0 } }

    fun biomass(species: Int, tiles: IntArray = IntArray(s.world.tiles) { it }) =
        tiles.sumOf { s.plants[it * Limits.MAX_PLANT_SPECIES + species].toInt() }

    fun alive(species: Int) = (0 until s.animals.count).count { s.animals.species[it].toInt() == species }

    fun animalHealth() = (0 until s.animals.count).map { s.animals.health[it] }.average()

    fun humanHealth() = (0 until s.humans.count).map { s.humans.health[it] }.average()

    fun deaths(cause: DeathCause) = s.years.sumOf { it.deaths[cause.ordinal] }

    // ---- Resources and knowledge

    fun supplies(tag: ResourceTag, tile: TileIndex) = simulation.context.resources.distance(tag, tile) == 0

    fun node(id: String): TechNode = s.tree.node(id)

    /** Gives every settler the earlier nodes of [id] and all that it asks them to have seen, lived and done, but not the node itself. */
    fun prepare(id: String) {
        val node = node(id)
        val earlier = node.knowledge.toList() + node.knowledgeAny.map { it.first() }
        for (person in people) {
            val slot = s.humans.slotOf(person)
            for (k in earlier) if (!knows(slot, k)) ok(Command.GrantNode(person, k))
            node.exposure.forEach { expose(slot, it) }
        }
    }

    /** Whether the needs of the node are within the reach of any of the first settlers. */
    fun needsMet(id: String) = living().any { meetsNeeds(s, it, node(id), simulation.context) }

    fun knows(slot: Int, node: Int) = s.humans.known[slot * 6 + node / 64] and (1L shl node) != 0L

    /** Whether any living person knows the node. */
    fun isKnown(id: String): Boolean = node(id).index.let { n -> (0 until s.humans.count).any { knows(it, n) } }

    /** The days until someone finds the node out, at most [most], or null. */
    fun discovery(id: String, most: Int = TEN_YEARS): Int? = daysUntil(most) { isKnown(id) }

    /**
     * As [discovery], with the player healing every settler on the way, so that they are all still there to find it out when the
     * time is up: hunger, thirst and illness would empty some villages within ten years.
     */
    fun tendedDiscovery(id: String, most: Int = TEN_YEARS): Int? = daysUntil(most) {
        if (s.tick % TEND_EVERY == 0) people.forEach { if (s.humans.slotOf(it) >= 0) ok(Command.Heal(it)) }
        isKnown(id)
    }

    private fun expose(slot: Int, exposure: Exposure) {
        val h = s.humans
        when (exposure) {
            is Exposure.PhenomenonSeen -> h.phenomena[slot] = h.phenomena[slot] or (1L shl exposure.index)

            is Exposure.Experience -> {
                val inDays = exposure.index == Counter.GROUP_YEARS.ordinal || exposure.index == Counter.CROWDED_LIVING.ordinal
                val value = if (inDays) exposure.atLeast * Limits.DAYS_PER_YEAR else exposure.atLeast
                h.experience[slot * Counter.entries.size + exposure.index] = value.toShort()
            }

            is Exposure.Did -> h.did[slot * (Instinct.entries.size + s.tree.actions.size) + exposure.index] = exposure.atLeast.toShort()

            is Exposure.MaterialSeen -> {
                val properties = listOf("hardness", "edge", "fertility", "poison", "fuel")
                for ((property, least) in exposure.min) see(slot, properties.indexOf(property), least, exposure.handled)
            }

            is Exposure.DepositSeen -> see(slot, 5 + exposure.anyOf.first().ordinal, exposure.min, exposure.handled)
        }
    }

    private fun see(slot: Int, sense: Int, value: Float, handled: Boolean) {
        val best = if (handled) s.humans.bestHandled else s.humans.bestSeen
        best[slot * 18 + sense] = maxOf(best[slot * 18 + sense].toInt(), (value * 10 + 0.5f).toInt()).toByte()
    }

    companion object {
        const val SIDE = 32
        const val YEAR = Limits.DAYS_PER_YEAR
        const val TEN_YEARS = 10 * YEAR
        private const val TEND_EVERY = 5

        const val GRAIN = 1
        const val PULSES = 2
        const val BERRY = 3
        const val TUBERS = 4
        const val CONIFER = 6
        const val PALM = 7
        const val GRASS = 0
        const val WEED = 12
        const val DEER = 0
        const val RABBIT = 5
        const val SMALL_FISH = 11

        val TREE: TechTree by lazy { TreeLoader.load(SmallWorld::class.java.getResource("/tech-tree.json")!!.readText()) }

        /** Loam, moist, under the default air; [patch] makes it what the test is about. */
        fun world(patch: SimState.() -> Unit = {}) = SmallWorld(
            makeState(SIDE, tree = TREE) {
                world.moisture.fill(60)
                patch()
            },
        )

        /** A fresh lake across the map south of the middle, six rows wide, so that nobody goes thirsty. */
        fun SimState.freshLake() {
            val lake = addBody(WaterKind.LAKE, nourishment = 6f, acid = 0f)
            for (y in 14..19) flowRow(lake, y)
        }

        /** A square of tiles, [radius] each way from ([x], [y]). */
        fun SimState.square(x: Int, y: Int, radius: Int): IntArray =
            (y - radius..y + radius).flatMap { row -> (x - radius..x + radius).map { tile(it, row) } }.toIntArray()
    }
}
