package game.perpetual.core.humans

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait

// Birth (spec 4.11): conception, the day of birth, and what happens to the unborn when their mother dies.

/** `Humans.unbornGenes` holds for each child 8 traits, 6 looks, the maximum age and 5 tolerances. */
private const val GENE_LENGTH = TRAITS + LOOKS + 1 + TOLERANCES
private const val AGE_AT = TRAITS + LOOKS

/** Children that one woman can carry. */
private const val PLACES = 2

/** Tiles from a birth within which a member of the settlement attends it (spec 5.4). */
private const val ATTENDING = 3

/** Values of `Humans.needs` for one person. Hunger is the first. */
internal const val NEEDS = 5

/** One day's chance of a child for each woman who can have one. [withBaby] is scratch space with room for everyone. */
internal fun conceptions(s: SimState, ctx: SimContext, calls: LifeCalls, withBaby: BooleanArray) {
    val h = s.humans
    if (conceptionFactor(h.count + s.unborn) <= 0f) return
    val rng = ctx.rng(Stream.LIFECYCLE)
    markMothersOfBabies(s, withBaby)
    for (slot in 0 until h.count) {
        if (h.sex[slot].toInt() != Sex.F.ordinal || h.dueTick[slot] >= 0 || h.settlement[slot] < 0) continue
        val years = ageYears(s, slot)
        // A Perpetual woman stays able to bear children (spec 7.1)
        if (years < LifecycleRates.ADULT_YEARS || (years > LifecycleRates.LAST_CHILD_YEARS && h.soul[slot] < 0)) continue
        val hunger = h.needs[slot * NEEDS]
        val food = ((LifecycleRates.FED_HUNGER - hunger) / LifecycleRates.HUNGER_SPAN).coerceIn(0f, 1f)
        if (food <= 0f) continue
        var scale = LifecycleRates.CONCEPTION * food * conceptionFactor(h.count + s.unborn)
        if (withBaby[slot]) scale *= LifecycleRates.WITH_BABY
        val hers = h.traits[slot * TRAITS + Trait.FERTILITY.ordinal]
        // Drawn first: looking a partner up allocates, so it is done only when the most fertile man could make this a child
        val draw = rng.float()
        if (draw >= scale * (hers + 1f)) continue
        val man = partnerOf(s, slot)
        if (man >= 0 && draw < scale * (hers + h.traits[man * TRAITS + Trait.FERTILITY.ordinal])) conceive(s, slot, man, ctx, calls)
    }
}

/** By slot: whether she has a child that is not yet 2. */
private fun markMothersOfBabies(s: SimState, found: BooleanArray) {
    val h = s.humans
    found.fill(false, 0, h.count)
    for (slot in 0 until h.count) {
        if (ageYears(s, slot) >= LifecycleRates.BABY_YEARS) continue
        val mother = h.slotOf(h.mother[slot])
        if (mother >= 0) found[mother] = true
    }
}

/**
 * The slot of the man she can have a child with, or -1: her partner, or without one the man of her settlement she is bonded to
 * most, above 40, who is not family and has no partner.
 */
private fun partnerOf(s: SimState, slot: Int): Int {
    val h = s.humans
    val bonds = s.minds[h.id[slot]]?.bonds ?: return -1
    var best = -1
    var strongest = LifecycleRates.BONDED
    for (i in bonds.indices) {
        val bond = bonds[i]
        val man = h.slotOf(bond.other)
        if (man < 0) continue
        // With a partner who lives, nobody else counts
        if (bond.kind == BondKind.PARTNER) return if (canFather(s, slot, man)) man else -1
        if (bond.kind == BondKind.PARENT || bond.kind == BondKind.CHILD || bond.strength <= strongest) continue
        if (!canFather(s, slot, man) || related(s, slot, man) || hasPartner(s, man)) continue
        best = man
        strongest = bond.strength
    }
    return best
}

private fun canFather(s: SimState, woman: Int, man: Int): Boolean {
    val h = s.humans
    return h.sex[man].toInt() == Sex.M.ordinal &&
        h.settlement[man] == h.settlement[woman] &&
        ageYears(s, man) >= LifecycleRates.ADULT_YEARS
}

private fun hasPartner(s: SimState, slot: Int): Boolean =
    s.minds[s.humans.id[slot]]?.bonds?.any { it.kind == BondKind.PARTNER && s.humans.slotOf(it.other) >= 0 } == true

/** Parent and child, or with a shared parent. */
private fun related(s: SimState, a: Int, b: Int): Boolean {
    val h = s.humans
    if (h.mother[a] == h.id[b] || h.father[a] == h.id[b] || h.mother[b] == h.id[a] || h.father[b] == h.id[a]) return true
    return (h.mother[a] >= 0 && h.mother[a] == h.mother[b]) || (h.father[a] >= 0 && h.father[a] == h.father[b])
}

/**
 * The woman in [slot] conceives by the man in slot [man]: one child, or twins where there is room for both. Their genes are drawn
 * now, and each takes a waiting soul if there is one (spec 7.2). Nothing happens when the world is full.
 */
internal fun conceive(s: SimState, slot: Int, man: Int, ctx: SimContext, calls: LifeCalls) {
    val h = s.humans
    val rng = ctx.rng(Stream.LIFECYCLE)
    val twins = rng.float() < LifecycleRates.TWINS
    val children = when {
        twins && PopulationCap.tryReserve(s, 2) -> 2
        PopulationCap.tryReserve(s, 1) -> 1
        else -> return
    }
    val hers = genesOf(s, slot)
    val his = genesOf(s, man)
    h.dueTick[slot] = s.tick + LifecycleRates.PREGNANCY_DAYS
    h.unbornFather[slot] = h.id[man]
    h.unborn[slot] = children.toByte()
    for (child in 0 until children) {
        val genes = calls.inheritGenes(hers, his, rng)
        val at = (slot * PLACES + child) * GENE_LENGTH
        genes.traits.copyInto(h.unbornGenes, at)
        genes.looks.copyInto(h.unbornGenes, at + TRAITS)
        h.unbornGenes[at + AGE_AT] = genes.maxAgeYears
        genes.tolerance.copyInto(h.unbornGenes, at + AGE_AT + 1)
        h.unbornSouls[slot * PLACES + child] = if (s.soulQueue.isEmpty()) -1 else calls.claimSoul(s)
    }
    mated(s, slot)
    mated(s, man)
}

private fun mated(s: SimState, slot: Int) {
    val did = s.humans.did
    val at = slot * (Instinct.entries.size + s.tree.actions.size) + Instinct.MATE.ordinal
    if (did[at] < Short.MAX_VALUE) did[at]++
}

private fun genesOf(s: SimState, slot: Int): Genes {
    val h = s.humans
    return Genes(
        h.traits.copyOfRange(slot * TRAITS, (slot + 1) * TRAITS),
        h.looks.copyOfRange(slot * LOOKS, (slot + 1) * LOOKS),
        h.maxAgeYears[slot],
        h.tolerance.copyOfRange(slot * TOLERANCES, (slot + 1) * TOLERANCES),
    )
}

private fun unbornGenesOf(s: SimState, slot: Int, child: Int): Genes {
    val all = s.humans.unbornGenes
    val at = (slot * PLACES + child) * GENE_LENGTH
    return Genes(
        all.copyOfRange(at, at + TRAITS),
        all.copyOfRange(at + TRAITS, at + AGE_AT),
        all[at + AGE_AT],
        all.copyOfRange(at + AGE_AT + 1, at + GENE_LENGTH),
    )
}

/** What a pregnancy holds, taken from the mother's slot before it is cleared. */
private class Womb(val mother: Int, val father: Int, val genes: List<Genes>, val souls: IntArray)

/** Clears the pregnancy in [slot]. The places stay reserved: each child is then born or gives its place up. */
private fun empty(s: SimState, slot: Int): Womb {
    val h = s.humans
    val children = h.unborn[slot].toInt()
    val womb = Womb(
        mother = h.id[slot],
        father = h.unbornFather[slot],
        genes = List(children) { unbornGenesOf(s, slot, it) },
        souls = IntArray(children) { h.unbornSouls[slot * PLACES + it] },
    )
    h.dueTick[slot] = -1
    h.unbornFather[slot] = -1
    h.unborn[slot] = 0
    h.unbornSouls.fill(-1, slot * PLACES, (slot + 1) * PLACES)
    return womb
}

/**
 * The day of birth for the woman [mother]. Each child is born, and may die at once; then she may die. The midwife and the healer of
 * her settlement lower both chances.
 */
internal fun deliver(s: SimState, mother: Int, ctx: SimContext, calls: LifeCalls, midwives: BestOfSettlement, healers: BestOfSettlement) {
    val h = s.humans
    val slot = h.slotOf(mother)
    if (slot < 0 || h.dueTick[slot] < 0) return
    val town = h.settlement[slot]
    val womb = empty(s, slot)
    val rng = ctx.rng(Stream.LIFECYCLE)

    // One draw, and the helpers are asked only when it could be a death
    fun dies(chance: Float): Boolean {
        val draw = rng.float()
        if (draw >= chance) return false
        val midwife = 1f / (1f + midwives.of(s, town, ctx))
        val healer = 1f / (1f + LifecycleRates.TREAT_AT_BIRTH * healers.of(s, town, ctx))
        return draw < chance * midwife * healer
    }

    for (child in womb.genes.indices) {
        val id = born(s, womb, child, ctx, calls)
        if (dies(LifecycleRates.NEWBORN_DEATH)) kill(s, id, DeathCause.CHILDBIRTH, ctx, calls)
    }
    if (dies(LifecycleRates.MOTHER_DEATH)) kill(s, mother, DeathCause.CHILDBIRTH, ctx, calls)
}

/**
 * The pregnancy of a woman who dies (spec 4.11). Before day 240 the unborn die with her; after it each lives one time in two where
 * a member of her settlement knows `operate`, else one in ten. The souls of the dead ones wait at the front of the queue.
 */
internal fun endPregnancy(s: SimState, mother: Int, ctx: SimContext, calls: LifeCalls) {
    val h = s.humans
    val slot = h.slotOf(mother)
    if (h.dueTick[slot] < 0) return
    val days = s.tick - (h.dueTick[slot] - LifecycleRates.PREGNANCY_DAYS)
    val chance = if (surgeonNear(s, slot)) LifecycleRates.VIABLE_WITH_SURGEON else LifecycleRates.VIABLE
    val womb = empty(s, slot)
    val lost = ArrayList<Int>()
    for (child in womb.genes.indices) {
        if (days >= LifecycleRates.VIABLE_DAYS && ctx.rng(Stream.LIFECYCLE).float() < chance) {
            born(s, womb, child, ctx, calls)
        } else {
            s.unborn--
            if (womb.souls[child] >= 0) lost += womb.souls[child]
        }
    }
    // Each goes to the front, so the last is put there first
    for (i in lost.indices.reversed()) calls.releaseSoul(s, lost[i])
}

/** Whether another member of the settlement of [slot] knows `operate`. */
private fun surgeonNear(s: SimState, slot: Int): Boolean {
    val h = s.humans
    val town = h.settlement[slot]
    val node = s.tree.actions.firstOrNull { it.id == "operate" }?.givenBy ?: return false
    if (town < 0) return false
    return (0 until h.count).any { it != slot && h.settlement[it] == town && s.knows(it, node) }
}

/** One child of [womb] comes into the world at the mother's side. The mother is still there, if only just. */
private fun born(s: SimState, womb: Womb, child: Int, ctx: SimContext, calls: LifeCalls): Int {
    val h = s.humans
    val tile = h.tile[h.slotOf(womb.mother)]
    val sex = if (ctx.rng(Stream.LIFECYCLE).int(2) == 0) Sex.F else Sex.M
    val id = createHuman(s, tile, sex, s.tick, womb.genes[child], womb.mother, womb.father, ctx, calls)
    val mother = h.slotOf(womb.mother)
    val slot = h.slotOf(id)
    h.settlement[slot] = h.settlement[mother]
    if (h.settlement[slot] >= 0) h.settledTick[slot] = s.tick
    h.home[slot] = h.home[mother]
    ctx.events += SimEvent(
        s.tick,
        EventKind.BIRTH,
        actor = id,
        other = womb.mother,
        tile = tile,
        actorName = h.name[slot],
        otherName = h.name[mother],
    )
    ctx.signs.raise(tile, Phenomenon.BIRTH_SEEN.ordinal)
    attended(s, mother, slot)
    if (womb.souls[child] >= 0) calls.inhabit(s, id, womb.souls[child])
    return id
}

/** Members of the mother's settlement within 3 tiles have attended a birth. */
private fun attended(s: SimState, mother: Int, child: Int) {
    val h = s.humans
    val town = h.settlement[mother]
    if (town < 0) return
    val side = s.world.side
    for (slot in 0 until h.count) {
        // Nor has anyone born today: a first twin does not attend the second, or the next birth
        if (slot == mother || slot == child || h.settlement[slot] != town || h.bornTick[slot] == s.tick) continue
        if (near(h.tile[slot], h.tile[mother], side, ATTENDING)) count(s, slot, Counter.BIRTHS_ATTENDED)
    }
}

/** Whether two tiles are at most [reach] apart (Chebyshev). */
internal fun near(a: Int, b: Int, side: Int, reach: Int): Boolean =
    kotlin.math.abs(a % side - b % side) <= reach && kotlin.math.abs(a / side - b / side) <= reach

internal fun ageYears(s: SimState, slot: Int): Int = (s.tick - s.humans.bornTick[slot]) / Limits.DAYS_PER_YEAR
