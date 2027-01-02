package game.perpetual.core.humans

import game.perpetual.core.behaviour.JoinedLand
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tol
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.poisonAt

/**
 * Step 7 of spec 2.11: the founders that `s.spec` asks for, adults of 18 to 35, women and men in turn, all on the best tile. The
 * first of them are the Perpetuals. A world with no dry land gets none.
 */
fun placeFounders(s: SimState, ctx: SimContext): Unit = placeFounders(s, ctx, RealCalls)

internal fun placeFounders(s: SimState, ctx: SimContext, calls: LifeCalls) {
    if (s.spec.founders <= 0) return
    val tile = bestTile(s, ctx)
    if (tile < 0) return
    val rng = ctx.rng(Stream.LIFECYCLE)
    for (i in 0 until s.spec.founders) {
        if (!PopulationCap.tryReserve(s, 1)) return
        val age = LifecycleRates.FOUNDER_AGE_LEAST * Limits.DAYS_PER_YEAR +
            rng.int(LifecycleRates.FOUNDER_AGE_SPAN * Limits.DAYS_PER_YEAR)
        val sex = if (i % 2 == 0) Sex.F else Sex.M
        val id = createHuman(s, tile, sex, s.tick - age, founderGenes(calls.randomGenes(rng)), -1, -1, ctx, calls)
        if (i < s.spec.perpetualFounders) calls.setPerpetual(s, id, true, ctx)
    }
}

/** The least oxygen a founder stands is exactly 3, as a child's is. */
private fun founderGenes(drawn: Genes): Genes {
    val tolerance = drawn.tolerance.copyOf()
    tolerance[Tol.OXYGEN_MIN.ordinal] = LifecycleRates.FOUNDER_OXYGEN_MIN
    return Genes(drawn.traits, drawn.looks, drawn.maxAgeYears, tolerance)
}

/**
 * Of the dry tiles with fresh water within 3, something to eat within 3, and neither poison nor heat that harms them, the one with the most food, on the land that
 * has the most of them: nomads soon need other places that they can walk to. Where no tile has all three, water counts before food and
 * food before poison. -1 with no dry land.
 */
private fun bestTile(s: SimState, ctx: SimContext): Int {
    val world = s.world
    val food = FloatArray(world.tiles)
    for (species in s.plantSpecies) {
        for (t in 0 until world.tiles) food[t] += s.plants[t * Limits.MAX_PLANT_SPECIES + species.id] * species.edible
    }
    val around = FloatArray(world.tiles) { foodAround(food, world.side, it) }
    val ranks = IntArray(world.tiles) { rankOf(s, ctx, it, around[it]) }
    val rank = ranks.max()
    if (rank < 0) return -1

    val lands = JoinedLand().apply { beginDay(s) }
    val places = IntArray(world.tiles + 1)
    for (t in 0 until world.tiles) if (ranks[t] == rank) places[lands.of(t)]++
    val land = places.indices.maxBy { places[it] }
    return (0 until world.tiles).filter { ranks[it] == rank && lands.of(it) == land }.maxBy { around[it] }
}

private fun foodAround(food: FloatArray, side: Int, t: Int): Float {
    val x = t % side
    val y = t / side
    val reach = LifecycleRates.FOUNDER_REACH
    var around = 0f
    for (ny in maxOf(0, y - reach)..minOf(side - 1, y + reach)) {
        for (nx in maxOf(0, x - reach)..minOf(side - 1, x + reach)) around += food[ny * side + nx]
    }
    return around
}

/** How good a tile is for founders, -1 where nobody can stand. */
private fun rankOf(s: SimState, ctx: SimContext, t: Int, food: Float): Int {
    val world = s.world
    if (world.water[t] != DRY || world.floodDays[t] != DRY || world.fireDays[t] != DRY) return -1
    var rank = 0
    if (ctx.resources.distance(ResourceTag.FRESH_WATER, t) <= LifecycleRates.FOUNDER_REACH) rank += WATERED
    if (food > 0f) rank += FED
    if (poisonAt(s, t) <= 0f && effectiveWarmth(s, t) <= LifecycleRates.FOUNDER_WARMTH_MOST) rank += CLEAN
    return rank
}

private const val DRY: Byte = 0
private const val WATERED = 4
private const val FED = 2
private const val CLEAN = 1
