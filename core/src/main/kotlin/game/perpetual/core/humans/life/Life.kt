package game.perpetual.core.humans

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex

/** How much of the usual chance of conception is left with this many living and unborn (spec 4.11). */
fun conceptionFactor(livingPlusUnborn: Int): Float =
    ((Limits.MAX_HUMANS - livingPlusUnborn).toFloat() / (Limits.MAX_HUMANS - Limits.TAPER_FROM)).coerceIn(0f, 1f)

/**
 * The one place where the cap of 10,000 is checked. [tryReserve] adds [count] places to [SimState.unborn] if living and unborn
 * stay within the cap; [createHuman] takes one of them.
 */
object PopulationCap {
    fun tryReserve(s: SimState, count: Int): Boolean {
        require(count >= 0) { "cannot reserve $count places" }
        if (count > Limits.MAX_HUMANS - s.humans.count - s.unborn) return false
        s.unborn += count
        return true
    }
}

/**
 * A new person with no knowledge, memories or bonds, in full health and with no needs. It takes one reserved place, so reserve
 * first. Genes that a living person already has are drawn again (spec 4.1). It raises no event: a founder is not a birth.
 */
fun createHuman(s: SimState, tile: TileIndex, sex: Sex, bornTick: Tick, genes: Genes, mother: Int, father: Int, ctx: SimContext): Int =
    createHuman(s, tile, sex, bornTick, genes, mother, father, ctx, RealCalls)

internal fun createHuman(
    s: SimState,
    tile: TileIndex,
    sex: Sex,
    bornTick: Tick,
    genes: Genes,
    mother: Int,
    father: Int,
    ctx: SimContext,
    calls: LifeCalls,
): Int {
    check(s.unborn > 0) { "no place was reserved for a new person" }
    val h = s.humans
    var own = genes
    while (someoneHas(s, own)) {
        val rng = ctx.rng(Stream.LIFECYCLE)
        own = if (mother < 0 && father < 0) calls.randomGenes(rng) else calls.inheritGenes(own, own, rng)
    }
    val parent = givenName(s, mother) ?: givenName(s, father)
    val name = calls.makeName(ctx.rng(Stream.NAMES), { asked -> (0 until h.count).any { h.name[it] == asked } }, parent)

    val id = s.nextId++
    val slot = h.add(id)
    h.name[slot] = name
    h.sex[slot] = sex.ordinal.toByte()
    h.mother[slot] = mother
    h.father[slot] = father
    h.bornTick[slot] = bornTick
    h.tile[slot] = tile
    own.traits.copyInto(h.traits, slot * TRAITS)
    own.looks.copyInto(h.looks, slot * LOOKS)
    h.maxAgeYears[slot] = own.maxAgeYears
    own.tolerance.copyInto(h.tolerance, slot * TOLERANCES)
    h.health[slot] = FULL
    s.minds[id] = Mind(ArrayList(), ArrayList(), IntArray(0))
    s.unborn--
    return id
}

/**
 * Ends a life (spec 4.12). A child on the way is born or lost first (4.11), and a Perpetual's soul is saved while the body is
 * still there. The mind stays: `MemorySystem` reads the bonds of the dead and removes it. During a tick only `LifecycleSystem`
 * may call this, because it moves slots. Nothing happens if [id] is not alive.
 */
fun kill(s: SimState, id: Int, cause: DeathCause, ctx: SimContext): Unit = kill(s, id, cause, ctx, RealCalls)

internal fun kill(s: SimState, id: Int, cause: DeathCause, ctx: SimContext, calls: LifeCalls) {
    val h = s.humans
    if (h.slotOf(id) < 0) return
    endPregnancy(s, id, ctx, calls)

    val slot = h.slotOf(id)
    val soul = h.soul[slot]
    val tile = h.tile[slot]
    val name = h.name[slot]
    if (soul >= 0) calls.onDeath(s, id, cause, ctx)
    ctx.events += SimEvent(
        s.tick,
        EventKind.DEATH,
        actor = id,
        other = soul,
        tile = tile,
        tag = cause.name,
        actorName = name,
        keep = soul >= 0 || id in s.pins,
    )
    h.remove(h.slotOf(id))
    seenBy(s, tile)
    if (h.count == 0) ctx.events += SimEvent(s.tick, EventKind.WORLD_EMPTY, keep = true)
}

/** Those in the same block as [tile] have seen a death (spec 5.4). */
private fun seenBy(s: SimState, tile: TileIndex) {
    val side = s.world.side
    val x = tile % side / Limits.BLOCK
    val y = tile / side / Limits.BLOCK
    val h = s.humans
    for (slot in 0 until h.count) {
        val there = h.tile[slot]
        if (there % side / Limits.BLOCK == x && there / side / Limits.BLOCK == y) count(s, slot, Counter.DEATHS_SEEN)
    }
}

internal fun count(s: SimState, slot: Int, counter: Counter) {
    val at = slot * Counter.entries.size + counter.ordinal
    val experience = s.humans.experience
    if (experience[at] < Short.MAX_VALUE) experience[at]++
}

/** The first name of a living parent, without what was added to make it unique, or null. */
private fun givenName(s: SimState, id: Int): String? {
    val slot = s.humans.slotOf(id)
    if (slot < 0) return null
    return s.humans.name[slot]?.substringBefore(" of ")?.trimEnd { it.isDigit() }?.trimEnd()
}

/** Whether a living person has these very genes. */
private fun someoneHas(s: SimState, genes: Genes): Boolean {
    val h = s.humans
    return (0 until h.count).any { slot ->
        h.maxAgeYears[slot] == genes.maxAgeYears &&
            genes.traits.indices.all { h.traits[slot * TRAITS + it] == genes.traits[it] } &&
            genes.looks.indices.all { h.looks[slot * LOOKS + it] == genes.looks[it] } &&
            genes.tolerance.indices.all { h.tolerance[slot * TOLERANCES + it] == genes.tolerance[it] }
    }
}

internal const val TRAITS = 8
internal const val LOOKS = 6
internal const val TOLERANCES = 5
internal const val FULL = 100f
