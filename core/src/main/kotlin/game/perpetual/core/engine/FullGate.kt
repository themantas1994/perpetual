package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.humans.PopulationCap
import game.perpetual.core.humans.changeBond
import game.perpetual.core.humans.createHuman
import game.perpetual.core.humans.linkFamily
import game.perpetual.core.humans.randomGenes
import game.perpetual.core.nature.seedLife
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.generateWorld
import game.perpetual.core.world.poisonAt

/**
 * The scenario `full` of the speed gate (spec 12.5): a world of the largest size in which 10,000 people who know 100 nodes each live
 * with 20,000 animals, under all the rules of the game. The land is a generated one after a year of nature. The people live in 60
 * settlements, from about 1,000 members down to 50, with homes, fields and stores, and each has a family, friends and as many
 * memories as an ordinary person can keep. Not everyone knows the same nodes, so there is something to teach.
 *
 * So many would not live long off that land, and the gate takes twenty minutes, some hundred years. So [simulation] adds one system
 * that keeps the world full: whoever has died is replaced, and so are animals, and no store runs empty.
 */
object FullGate {
    const val SIDE = 256
    const val PEOPLE = Limits.MAX_HUMANS
    const val ANIMALS = Limits.MAX_ANIMALS
    const val NODES = 100

    /** What the table of spec 9.8 asks of the reference phone, in ticks a second. */
    const val NEEDED_AT_FIRST = 30
    const val NEEDED_LATER = 20

    /** Makes the world, which takes seconds. [onProgress] gets the share done, and ends the work if it throws. */
    fun state(tree: TechTree, seed: Long = 1, onProgress: (Float) -> Unit = {}): SimState {
        val air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f)
        val s = generateWorld(WorldSpec(seed, SIDE, 0.45f, 2f, 1f, air, founders = 0, perpetualFounders = 0), tree)
        s.name = "Speed test"
        seedLife(s, createRng(seed, Stream.NATURE))
        val nature = newSimulation(s)
        for (day in 1..Limits.DAYS_PER_YEAR) {
            nature.step()
            onProgress(LAND_SHARE * day / Limits.DAYS_PER_YEAR)
        }
        val crowd = Crowd(tree)
        crowd.settle(s, nature.context) { onProgress(LAND_SHARE + (1 - LAND_SHARE) * it) }
        crowd.update(s, nature.context)
        return s
    }

    /** As [newSimulation], with the system that keeps the world full. */
    fun simulation(state: SimState, rng: Map<Stream, LongArray>? = null, log: Log? = null, strict: Boolean = false): Simulation =
        simulationWith(listOf(Crowd(state.tree)), state, rng, log, strict)

    private const val LAND_SHARE = 0.7f
}

/** Fills a world with people and animals, and keeps it full from then on. */
private class Crowd(tree: TechTree) : SimSystem {
    override val name: String = "crowd"

    /** The nodes that people know some of, and those of them that no other needs, of which each person lacks [LACKED]. */
    private val nodes = tree.nodes.sortedBy { it.era }.take(FullGate.NODES + LACKED).map { it.index }.toIntArray()
    private val ends = nodes.filter { node ->
        nodes.none { tree.nodes[it].knowledge.contains(node) || tree.nodes[it].knowledgeAny.any { choice -> node in choice } }
    }.toIntArray()
    private val order = ends.copyOf()

    override fun update(state: SimState, ctx: SimContext) {
        val rng = ctx.rng(Stream.GOD)
        if (state.settlements.isNotEmpty()) while (join(state, ctx, rng)) Unit
        addAnimals(state, rng)
        for (i in state.settlements.indices) feed(state.settlements[i])
    }

    private fun feed(town: Settlement) {
        val stock = town.stock
        if (stock[Good.FOOD.ordinal] < LEAST_FOOD) stock[Good.FOOD.ordinal] = MOST_FOOD
    }

    // ---- People

    fun settle(s: SimState, ctx: SimContext, onProgress: (Float) -> Unit) {
        val rng = ctx.rng(Stream.GOD)
        for (node in nodes) {
            s.nodeState[node] = 1
            s.firstKnown[node] = s.tick
        }
        val homes = places(s, ctx, rng)
        val weight = (0 until homes.size).sumOf { 1.0 / (it + LARGEST) }
        for ((i, home) in homes.withIndex()) {
            val size = (FullGate.PEOPLE / (i + LARGEST) / weight).toInt()
            val town = found(s, home, rng)
            val first = s.humans.count
            repeat(size) { PopulationCap.tryReserve(s, 1) && addTo(s, town, first, ctx, rng) }
            for (slot in first until s.humans.count) befriend(s, slot, first, rng)
            onProgress(s.humans.count / FullGate.PEOPLE.toFloat())
        }
    }

    /** Dry tiles near fresh water, apart from each other, in no order. */
    private fun places(s: SimState, ctx: SimContext, rng: Rng): List<TileIndex> {
        val found = ArrayList<TileIndex>()
        var tries = TRIES
        while (found.size < TOWNS && tries-- > 0) {
            val t = rng.int(s.world.tiles)
            val suits = isFree(s, t) && ctx.resources.distance(ResourceTag.FRESH_WATER, t) <= TO_WATER && poisonAt(s, t) <= 0f
            if (suits && found.all { away(s, it, t) >= APART }) found += t
        }
        return found
    }

    private fun isFree(s: SimState, t: TileIndex): Boolean =
        s.world.water[t].toInt() == 0 && s.world.siteType[t].toInt() == 0 && s.world.fireDays[t].toInt() == 0

    private fun away(s: SimState, a: TileIndex, b: TileIndex): Int {
        val side = s.world.side
        return maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))
    }

    private fun found(s: SimState, home: TileIndex, rng: Rng): Settlement {
        val language = s.nextId++
        s.languages += Language(language, -1, s.tick)
        val stock = FloatArray(Good.entries.size) { 20f + rng.int(80) }
        val town = Settlement(s.nextId++, "Town $home", home, language, -1, s.tick, s.tick, stock, true, 2f, 0.5f)
        feed(town)
        s.settlements += town
        build(s, home, rng)
        return town
    }

    /** Homes, fields and works round [home], on free land. */
    private fun build(s: SimState, home: TileIndex, rng: Rng) {
        val side = s.world.side
        for (y in maxOf(0, home / side - AROUND)..minOf(side - 1, home / side + AROUND)) {
            for (x in maxOf(0, home % side - AROUND)..minOf(side - 1, home % side + AROUND)) {
                val t = y * side + x
                if (t == home || !isFree(s, t) || rng.int(3) > 0) continue
                s.world.siteType[t] = SITES[rng.int(SITES.size)].ordinal.toByte()
                s.world.siteLevel[t] = 1
                s.world.siteCondition[t] = (50 + rng.int(51)).toByte()
            }
        }
    }

    /** A newcomer where somebody lives already, if there is room in the world. */
    private fun join(s: SimState, ctx: SimContext, rng: Rng): Boolean {
        if (!PopulationCap.tryReserve(s, 1)) return false
        val like = if (s.humans.count == 0) -1 else s.humans.settlement[rng.int(s.humans.count)]
        val town = s.settlement(like) ?: s.settlements[rng.int(s.settlements.size)]
        addTo(s, town, s.humans.count, ctx, rng)
        return true
    }

    /** One more member of [town], of any age below 70. A child gets a mother from among the slots from [first] on, if one is found. */
    private fun addTo(s: SimState, town: Settlement, first: Int, ctx: SimContext, rng: Rng): Boolean {
        val h = s.humans
        val age = rng.int(OLDEST * Limits.DAYS_PER_YEAR)
        val sex = if (rng.int(2) == 0) Sex.F else Sex.M
        val mother = if (age < GROWN * Limits.DAYS_PER_YEAR) motherAmong(s, first, age, rng) else -1
        val id = createHuman(s, town.home, sex, s.tick - age, randomGenes(rng), mother, -1, ctx)
        val slot = h.slotOf(id)
        h.settlement[slot] = town.id
        h.settledTick[slot] = s.tick - age
        ends.copyInto(order)
        for (i in 0 until LACKED) {
            val chosen = i + rng.int(order.size - i)
            order[i] = order[chosen].also { order[chosen] = order[i] }
        }
        for (node in nodes) {
            if ((0 until LACKED).any { order[it] == node }) continue
            val at = slot * 6 + node / 64
            h.known[at] = h.known[at] or (1L shl node % 64)
            h.skill[slot * s.tree.nodes.size + node] = rng.int(100).toByte()
            h.lastUsed[slot * s.tree.nodes.size + node] = (s.tick / 30).toShort()
        }
        for (i in 0 until Instinct.entries.size) h.did[slot * (Instinct.entries.size + s.tree.actions.size) + i] = rng.int(1_000).toShort()
        val mind = s.minds.getValue(id)
        mind.languages = intArrayOf(town.language)
        repeat(Limits.ORDINARY_MEMORIES) { mind.memories += memory(s, town, slot, rng) }
        if (mother >= 0) linkFamily(s, s.minds.getValue(mother), mind, mother, id, BondKind.CHILD, BondKind.PARENT)
        return true
    }

    private fun motherAmong(s: SimState, first: Int, age: Int, rng: Rng): Int {
        val h = s.humans
        if (first >= h.count) return -1
        repeat(MOTHERS_TRIED) {
            val slot = first + rng.int(h.count - first)
            val years = (s.tick - h.bornTick[slot] - age) / Limits.DAYS_PER_YEAR
            if (h.sex[slot].toInt() == Sex.F.ordinal && years in GROWN..LAST_CHILD) return h.id[slot]
        }
        return -1
    }

    /** Something of the kinds that fill a memory, near home. */
    private fun memory(s: SimState, town: Settlement, slot: Int, rng: Rng): Memory {
        val side = s.world.side
        val x = (town.home % side + rng.int(2 * AROUND + 1) - AROUND).coerceIn(0, side - 1)
        val y = (town.home / side + rng.int(2 * AROUND + 1) - AROUND).coerceIn(0, side - 1)
        val other = rng.int(slot + 1)
        val kind = KINDS[rng.int(KINDS.size)]
        val tag = if (kind == EventKind.LESSON) s.tree.nodes[nodes[rng.int(nodes.size)]].id else null
        val feeling = if (kind == EventKind.LESSON) 10 else -40 + rng.int(100)
        val name = s.humans.name[other]
        return Memory(s.tick - rng.int(s.tick + 1), kind, s.humans.id[other], y * side + x, tag, feeling.toByte(), 20f + rng.int(75), name)
    }

    private fun befriend(s: SimState, slot: Int, first: Int, rng: Rng) {
        val h = s.humans
        repeat(FRIENDS) { changeBond(s, h.id[slot], h.id[first + rng.int(h.count - first)], rng.int(60).toFloat()) }
    }

    // ---- Animals

    /** Another beside one that lives, of its kind, until there are as many as a world holds. */
    private fun addAnimals(s: SimState, rng: Rng) {
        val a = s.animals
        val living = a.count
        if (living == 0) return
        while (a.count < FullGate.ANIMALS) {
            val like = rng.int(living)
            val slot = a.add(s.nextId++)
            a.species[slot] = a.species[like]
            a.tile[slot] = a.tile[like]
            a.bornTick[slot] = a.bornTick[like]
            a.energy[slot] = FULL
            a.health[slot] = FULL
            a.female[slot] = rng.int(2) == 0
            a.temper[slot] = a.temper[like]
            a.tolerance.copyInto(a.tolerance, slot * TOLERANCES, like * TOLERANCES, (like + 1) * TOLERANCES)
        }
    }

    private companion object {
        const val TOWNS = 60
        const val LACKED = 15

        /** Sizes fall as 1/3, 1/4, 1/5 and so on. */
        const val LARGEST = 3
        const val APART = 9
        const val TO_WATER = 3
        const val TRIES = 200_000
        const val AROUND = 8
        const val OLDEST = 70
        const val GROWN = 18
        const val LAST_CHILD = 44
        const val MOTHERS_TRIED = 12
        const val FRIENDS = 5
        const val FULL = 100f
        const val TOLERANCES = 5
        const val LEAST_FOOD = 500f
        const val MOST_FOOD = 5_000f

        /** What is built, homes and fields twice as often as the rest. */
        val SITES = arrayOf(SiteType.HOUSE, SiteType.STONE_HOUSE, SiteType.FIELD, SiteType.FIELD, SiteType.WORKSHOP, SiteType.STORE)
        val KINDS = arrayOf(EventKind.LESSON, EventKind.INJURY, EventKind.FIRST_SIGHT, EventKind.DEATH, EventKind.JOURNEY)
    }
}
