package game.perpetual.tools.soak

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.growLife
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.knowledge.TreeLoader
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import game.perpetual.core.world.generateWorld
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val USAGE =
    "Usage: soak [--years N] [--seeds A..B] [--side 128|192|256] [--founders 0..60] [--perpetuals 0..60] [--oxygen 0..10]"

/** The nodes whose first year is told: fire, farming, writing and smelting. */
private val milestones = listOf(FIRE, "farming", "writing", "smelting")

/** How one world went. [fault] is null if it kept to the rules, otherwise the day and what was wrong. */
internal class SoakResult(
    val people: Int,
    /** People at the end of every [TOLD_EVERY] years, and the most there ever were. */
    val peopleThen: List<Int>,
    val mostPeople: Int,
    val settlements: Int,
    /** How many nodes anyone ever knew. */
    val nodesFound: Int,
    val animals: Int,
    /** The names of the species of which nothing lives any more. */
    val animalsLost: List<String>,
    val plantsLost: List<String>,
    val firstYears: Map<String, Int>,
    val deaths: Map<DeathCause, Int>,
    /** The days of the run, and the time that the slowest of them and all together took. */
    val days: Int,
    val slowestNanos: Long,
    val nanos: Long,
    val fault: String?,
    /** Perpetuals alive, souls that wait for a body, and how often one was born again. */
    val perpetuals: Int,
    val waitingSouls: Int,
    val rebirths: Int,
    /** The most memories that one Perpetual holds, living or as a soul: they are never dropped (spec 7.1). */
    val mostMemories: Int,
    /** The size of the world's save at the end, 0 if the world failed. */
    val saveBytes: Int,
)

/**
 * Long runs of many worlds (spec 12.4), each made as the app makes it: five years of nature, then the founders, then the years of the
 * run. Exit code 1 if a world fails: an exception, a value out of range, which the strict state check turns into one, a cap that is
 * passed, somebody who makes fire in air in which nothing burns, or a soul that is not in exactly one body, womb or place of the
 * queue. The balance targets are told and do not fail it: assignment C3 tunes them. Exit code 2 for a wrong option.
 */
fun soak(args: List<String>): Int {
    val options = linkedMapOf(
        "--years" to "500",
        "--seeds" to "1..20",
        "--side" to "128",
        "--founders" to "30",
        "--perpetuals" to "2",
        "--oxygen" to "7",
    )
    val known = args.chunked(2).all { pair -> (pair.size == 2 && pair[0] in options).also { if (it) options[pair[0]] = pair[1] } }
    val years = options.getValue("--years").toIntOrNull() ?: 0
    val side = options.getValue("--side").toIntOrNull()
    val founders = options.getValue("--founders").toIntOrNull() ?: -1
    val perpetuals = options.getValue("--perpetuals").toIntOrNull() ?: -1
    val oxygen = options.getValue("--oxygen").toFloatOrNull() ?: -1f
    val ends = options.getValue("--seeds").split("..").map { it.toIntOrNull() }
    val first = ends.first()
    val last = ends.last()
    val rightSeeds = ends.size <= 2 && first != null && last != null && first <= last
    val rightPeople = founders in 0..MAX_FOUNDERS && perpetuals in 0..MAX_FOUNDERS
    val rightWorld = side in listOf(128, 192, 256) && rightPeople && oxygen in 0f..10f
    if (!known || years !in 1..MAX_YEARS || !rightWorld || !rightSeeds) {
        System.err.println(USAGE)
        return 2
    }

    val tree = TreeLoader.load(TreeLoader::class.java.getResource("/tech-tree.json")!!.readText())
    println(
        "Worlds of $years years, side $side, oxygen $oxygen, with $founders founders, ${minOf(perpetuals, founders)} of them Perpetuals, " +
            "after 5 years of nature. Years are as the game counts them.",
    )
    println("  seed people  most towns nodes animals species-kept ${milestones.joinToString(" ")} slowest-tick ticks/s deaths")
    var failed = 0
    val targets = Targets()
    for (seed in first..last) {
        val state = generateWorld(spec(seed.toLong(), side!!, founders, minOf(perpetuals, founders), oxygen), tree)
        val result = grow(state) ?: soakWorld(state, newSimulation(state, strict = true), years * Limits.DAYS_PER_YEAR)
        println(line(seed, state, result))
        println("         people every $TOLD_EVERY years: ${result.peopleThen.joinToString(" ").ifEmpty { "-" }}")
        println("         animals lost: ${result.animalsLost.orDash()}; plants lost: ${result.plantsLost.orDash()}")
        println(
            "         Perpetuals: ${result.perpetuals} living, ${result.waitingSouls} souls waiting, " +
                "born again ${result.rebirths} times; most memories of one ${result.mostMemories}; " +
                "save ${result.saveBytes / BYTES_PER_KB} KB",
        )
        targets.count(state, result)
        if (result.fault != null) {
            failed++
            println("    FAILED on ${result.fault}")
        }
    }
    println(
        "Passed: ${last - first + 1 - failed} worlds. Failed: $failed. " +
            "Checked: no exception, no value out of range, caps never passed, no fire below oxygen 5, every soul in one place.",
    )
    targets.tell(years, founders, oxygen)
    return if (failed == 0) 0 else 1
}

/** What spec 12.4 wants of default worlds, over all worlds of a run. Told, not judged: assignment C3 tunes the numbers. */
private class Targets {
    private var worlds = 0
    private var empty = 0
    private var fire = 0
    private var steel = 0
    private var rich = 0

    fun count(state: SimState, result: SoakResult) {
        worlds++
        if (result.people == 0) empty++
        if (FIRE in result.firstYears) fire++
        if (firstYear(state, state.tree, "steel-making") != null) steel++
        if (state.animalSpecies.size - result.animalsLost.size >= SPECIES_WANTED) rich++
    }

    fun tell(years: Int, founders: Int, oxygen: Float) {
        println("Told, not judged (assignment C3 tunes them):")
        if (founders == 0) {
            println("  Keep $SPECIES_WANTED animal species: $rich of $worlds worlds. Wanted: 90% for 200 years without people.")
        } else if (oxygen >= Limits.FIRE_OXYGEN) {
            println("  Lost all people: $empty of $worlds worlds in $years years. Wanted: under 20% in 500.")
            println("  Make fire: $fire of $worlds worlds. Wanted: at least 70% by year 500.")
            println("  Make steel: $steel of $worlds worlds. Wanted: none by year 500.")
        }
    }
}

/** Gives [state] its first life and its five years of nature. Null if all went well, otherwise the end of this world. */
private fun grow(state: SimState): SoakResult? = try {
    growLife(state, strict = true)
    null
} catch (e: Throwable) {
    resultOf(state, null, 0, 0, 0, "day ${state.tick}, in the first five years: ${e.message ?: e}")
}

/** Runs [state] for [days], or until something is wrong. */
internal fun soakWorld(state: SimState, simulation: Simulation, days: Int): SoakResult {
    var fault: String? = null
    var slowest = 0L
    var total = 0L
    var day = 0
    var most = 0
    val then = ArrayList<Int>()
    while (day < days && fault == null) {
        val start = System.nanoTime()
        try {
            simulation.step()
        } catch (e: Throwable) {
            fault = "day $day: ${e.message ?: e}"
        }
        val taken = System.nanoTime() - start
        total += taken
        slowest = maxOf(slowest, taken)
        val people = state.humans.count + state.unborn
        if (people > Limits.MAX_HUMANS) fault = "day $day: $people people and unborn children"
        if (state.animals.count > Limits.MAX_ANIMALS) fault = "day $day: ${state.animals.count} animals"
        if (state.world.air.oxygen < Limits.FIRE_OXYGEN && firstYear(state, state.tree, FIRE) != null) {
            fault = "day $day: somebody makes fire where nothing burns"
        }
        if (fault == null && !soulsInPlace(state)) fault = "day $day: a soul is not in one place"
        day++
        most = maxOf(most, state.humans.count)
        if (day % (TOLD_EVERY * Limits.DAYS_PER_YEAR) == 0) then += state.humans.count
    }
    return resultOf(state, simulation, day, slowest, total, fault, most, then)
}

/** Whether each soul is in one body, in one womb or once in the queue, and nothing else points at a soul (spec 7.2). */
private fun soulsInPlace(s: SimState): Boolean {
    if (s.souls.isEmpty() && s.soulQueue.isEmpty()) return (0 until s.humans.count).none { s.humans.soul[it] >= 0 }
    val h = s.humans
    val held = ArrayList<Int>(s.soulQueue)
    for (slot in 0 until h.count) {
        if (h.soul[slot] >= 0) held += h.soul[slot]
        for (child in 0 until h.unborn[slot]) {
            val soul = h.unbornSouls[slot * CHILDREN + child]
            if (soul >= 0) held += soul
        }
    }
    held.sort()
    return held == s.souls.map { it.id }.sorted()
}

private fun resultOf(
    state: SimState,
    simulation: Simulation?,
    days: Int,
    slowest: Long,
    total: Long,
    fault: String?,
    most: Int = 0,
    then: List<Int> = emptyList(),
): SoakResult {
    val animals = state.animals
    // A world that failed may count more animals than there is room for
    val living = (0 until minOf(animals.count, Limits.MAX_ANIMALS)).mapTo(HashSet()) { animals.species[it].toInt() }
    val h = state.humans
    val perpetuals = (0 until h.count).filter { h.soul[it] >= 0 }
    val ofLiving = perpetuals.maxOfOrNull { state.minds[h.id[it]]?.memories?.size ?: 0 } ?: 0
    val ofSouls = state.souls.maxOfOrNull { it.memories.size } ?: 0
    return SoakResult(
        people = state.humans.count,
        peopleThen = then,
        mostPeople = most,
        settlements = state.settlements.size,
        nodesFound = state.firstKnown.count { it >= 0 },
        animals = animals.count,
        animalsLost = state.animalSpecies.filterNot { it.id in living }.map { it.name },
        plantsLost = state.plantSpecies.filterNot { it.alive }.map { it.name },
        firstYears = milestones.mapNotNull { id -> firstYear(state, state.tree, id)?.let { id to it } }.toMap(),
        deaths = DeathCause.entries.associateWith { cause -> state.years.sumOf { it.deaths[cause.ordinal] } }.filterValues { it > 0 },
        days = days,
        slowestNanos = slowest,
        nanos = total,
        fault = fault,
        perpetuals = perpetuals.size,
        waitingSouls = state.soulQueue.size,
        rebirths = state.chronicle.count { it.kind == EventKind.REBIRTH },
        mostMemories = maxOf(ofLiving, ofSouls),
        saveBytes = if (fault == null && simulation != null) saveSize(state, simulation) else 0,
    )
}

private fun saveSize(state: SimState, simulation: Simulation): Int {
    val file = ByteArrayOutputStream()
    SaveCodec.write(state, simulation.rngStates(), SaveMeta(0, "soak"), file)
    return file.size()
}

private fun firstYear(state: SimState, tree: TechTree, id: String): Int? {
    val node = tree.nodes.firstOrNull { it.id == id } ?: return null
    return state.firstKnown[node.index].takeIf { it >= 0 }?.let { it / Limits.DAYS_PER_YEAR + 1 }
}

/** The defaults of the New World screen (spec 2.11), but for what the run sets. */
private fun spec(seed: Long, side: Int, founders: Int, perpetuals: Int, oxygen: Float) = WorldSpec(
    seed = seed,
    side = side,
    seaLevel = 0.45f,
    latitude = 2f,
    richness = 1f,
    air = Air(oxygen = oxygen, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f),
    founders = founders,
    perpetualFounders = perpetuals,
)

private fun line(seed: Int, state: SimState, r: SoakResult): String {
    val years = milestones.joinToString(" ") { id -> (r.firstYears[id]?.toString() ?: "-").padStart(id.length) }
    val deaths = r.deaths.entries.joinToString(", ") { "${it.key.name.lowercase()} ${it.value}" }.ifEmpty { "-" }
    return String.format(
        Locale.ROOT,
        "%6d %6d %5d %5d %5d %7d %12s %s %9.1f ms %7.0f %s",
        seed,
        r.people,
        r.mostPeople,
        r.settlements,
        r.nodesFound,
        r.animals,
        "${state.animalSpecies.size - r.animalsLost.size} of ${state.animalSpecies.size}",
        years,
        r.slowestNanos / 1e6,
        r.days * 1e9 / maxOf(1, r.nanos),
        deaths,
    )
}

private fun List<String>.orDash() = joinToString().ifEmpty { "-" }

private const val FIRE = "make-fire"

/** Children that one woman can carry, as `Humans.unbornSouls` holds them. */
private const val CHILDREN = 2

private const val BYTES_PER_KB = 1024

/** How many years lie between two counts of the people. */
internal const val TOLD_EVERY = 25

/** The most that New World offers. */
private const val MAX_FOUNDERS = 60

/** The goal of spec 12.4: 10 of the 14 default species. */
private const val SPECIES_WANTED = 10

/** Days have to fit into an Int. */
private const val MAX_YEARS = 100_000
