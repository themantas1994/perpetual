package game.perpetual.core.perpetual

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.humans.changeBond

// Spec 7. A soul holds data only between lives: while it is in a body, the body holds the live data and the soul keeps its id,
// the first name and the past lives.

/** Values of `Humans.known`, `Humans.bestSeen` and `Humans.bestHandled` for one person. */
private const val KNOWN = 6
private const val SENSES = 18

/** Children that one woman can carry, as `Humans.unbornSouls` holds them. */
private const val PLACES = 2

/** `Humans.lastUsed` counts in units of this many days. */
private const val USE_UNIT = 30

/**
 * The Perpetual [id] dies: the body is copied into the soul, which enters a pregnancy that has room or else joins the back of the
 * queue (7.2). `kill` calls this while the body is still there. Nothing happens for someone without a soul.
 */
fun onDeath(s: SimState, id: Int, cause: DeathCause, ctx: SimContext) {
    val h = s.humans
    val slot = h.slotOf(id)
    if (slot < 0) return
    val soul = soulWith(s, h.soul[slot]) ?: return

    // New lists and arrays: a soul never shares one with a mind or a slot (13.1)
    val mind = s.minds[id]
    soul.memories = if (mind == null) ArrayList() else ArrayList(mind.memories)
    soul.bonds = mind?.bonds?.mapTo(ArrayList()) { Bond(it.other, it.kind, it.strength) } ?: ArrayList()
    soul.languages = mind?.languages?.copyOf() ?: IntArray(0)
    soul.known = h.known.copyOfRange(slot * KNOWN, (slot + 1) * KNOWN)
    soul.skill = h.skill.copyOfRange(slot * s.tree.nodes.size, (slot + 1) * s.tree.nodes.size)
    soul.phenomena = h.phenomena[slot]
    soul.bestSeen = h.bestSeen.copyOfRange(slot * SENSES, (slot + 1) * SENSES)
    soul.bestHandled = h.bestHandled.copyOfRange(slot * SENSES, (slot + 1) * SENSES)
    soul.experience = h.experience.copyOfRange(slot * Counter.entries.size, (slot + 1) * Counter.entries.size)
    soul.did = h.did.copyOfRange(slot * deeds(s), (slot + 1) * deeds(s))

    soul.pastLives += PastLife(h.name[slot] ?: soul.firstName, h.bornTick[slot], s.tick, h.tile[slot], cause)
    soul.waitingSince = s.tick
    if (!enterWomb(s, soul.id, ctx)) s.soulQueue.addLast(soul.id)
}

/**
 * Puts the soul with a child on the way that has none, in a pregnancy with more than 30 days left, chosen at random among those.
 * False if there is no such pregnancy.
 */
private fun enterWomb(s: SimState, soul: Int, ctx: SimContext): Boolean {
    var open = 0
    for (slot in 0 until s.humans.count) if (freePlace(s, slot) >= 0) open++
    if (open == 0) return false
    var pick = ctx.rng(Stream.PERPETUAL).int(open)
    for (slot in 0 until s.humans.count) {
        val place = freePlace(s, slot)
        if (place >= 0 && pick-- == 0) {
            s.humans.unbornSouls[place] = soul
            return true
        }
    }
    return false
}

/** Where `unbornSouls` has room for a soul in the pregnancy of [slot], or -1. */
private fun freePlace(s: SimState, slot: Int): Int {
    val h = s.humans
    if (h.dueTick[slot] < 0 || h.dueTick[slot] - s.tick <= PerpetualRates.WOMB_DAYS_LEFT) return -1
    for (child in 0 until h.unborn[slot]) if (h.unbornSouls[slot * PLACES + child] < 0) return slot * PLACES + child
    return -1
}

/** Takes the soul at the front of the queue for a new pregnancy, or -1 if none waits. It keeps the tick it began to wait. */
fun claimSoul(s: SimState): Int = if (s.soulQueue.isEmpty()) -1 else s.soulQueue.removeFirst()

/** A pregnancy ended without a living child: its soul goes to the front of the queue (7.2). */
fun releaseSoul(s: SimState, soul: Int) {
    if (soulWith(s, soul) != null && soul !in s.soulQueue) s.soulQueue.addFirst(soul)
}

/**
 * The newborn [child] is the next life of [soul] (7.1, 7.4): it gets the memories, nodes, skills, exposures, counters and
 * languages, and its bonds to the living at half strength. Raises REBIRTH.
 */
fun inhabit(s: SimState, child: Int, soul: Int) {
    val h = s.humans
    val slot = h.slotOf(child)
    val old = soulWith(s, soul)
    if (slot < 0 || old == null) return

    h.soul[slot] = soul
    old.known.copyInto(h.known, slot * KNOWN)
    old.skill.copyInto(h.skill, slot * s.tree.nodes.size)
    h.phenomena[slot] = old.phenomena
    old.bestSeen.copyInto(h.bestSeen, slot * SENSES)
    old.bestHandled.copyInto(h.bestHandled, slot * SENSES)
    old.experience.copyInto(h.experience, slot * Counter.entries.size)
    old.did.copyInto(h.did, slot * deeds(s))
    // The skills count as used today, so that one who later loses the status does not lose them all to disuse at once
    val today = (s.tick / USE_UNIT).toShort()
    for (node in s.tree.nodes.indices) {
        if (old.known[node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L) h.lastUsed[slot * s.tree.nodes.size + node] = today
    }

    val mind = s.minds.getOrPut(child) { Mind(ArrayList<Memory>(), ArrayList(), IntArray(0)) }
    mind.memories.addAll(old.memories)
    mind.languages = old.languages.copyOf()
    for (bond in old.bonds) changeBond(s, child, bond.other, bond.strength / 2)

    empty(s, old)
    old.waitingSince = -1
    s.events += SimEvent(
        s.tick,
        EventKind.REBIRTH,
        actor = child,
        other = soul,
        tile = h.tile[slot],
        actorName = h.name[slot],
        otherName = old.firstName,
        keep = true,
    )
}

/** Whether the body of the person in [slot] is old enough for [n] (7.3). This holds for everyone. */
fun bodyCan(s: SimState, slot: Int, n: TechNode): Boolean = s.tick - s.humans.bornTick[slot] >= n.minAge * Limits.DAYS_PER_YEAR

/**
 * Gives or takes away the status of a living person (7.5). Who gets it has a new soul; who loses it keeps their nodes and
 * memories, the soul is deleted, and over their maximum age they get a new one of 1 day to 5 years more, at most 132 (older than
 * that, they die of age that day). Nothing happens if they already are as asked.
 */
fun setPerpetual(s: SimState, human: Int, value: Boolean, ctx: SimContext) {
    val h = s.humans
    val slot = h.slotOf(human)
    if (slot < 0 || (h.soul[slot] >= 0) == value) return
    if (value) {
        val soul = newSoul(s, h.name[slot].orEmpty())
        s.souls += soul
        h.soul[slot] = soul.id
        return
    }
    val soul = h.soul[slot]
    h.soul[slot] = -1
    s.souls.removeAll { it.id == soul }
    s.soulQueue.remove(soul)
    val days = s.tick - h.bornTick[slot]
    if (days.toFloat() / Limits.DAYS_PER_YEAR >= h.maxAgeYears[slot]) {
        val more = 1 + ctx.rng(Stream.PERPETUAL).int(PerpetualRates.EXTRA_DAYS_MOST)
        h.maxAgeYears[slot] = minOf(PerpetualRates.OLDEST_YEARS, (days + more).toFloat() / Limits.DAYS_PER_YEAR)
    }
}

private fun newSoul(s: SimState, firstName: String): Soul = Soul(
    id = s.nextId++,
    firstName = firstName,
    waitingSince = -1,
    pastLives = ArrayList(),
    memories = ArrayList(),
    bonds = ArrayList(),
    languages = IntArray(0),
    known = LongArray(KNOWN),
    skill = ByteArray(s.tree.nodes.size),
    phenomena = 0,
    bestSeen = ByteArray(SENSES),
    bestHandled = ByteArray(SENSES),
    experience = ShortArray(Counter.entries.size),
    did = ShortArray(deeds(s)),
)

/** Leaves the soul with no data of its own, as it is while a body holds them. The arrays keep their sizes: the save writes them. */
private fun empty(s: SimState, soul: Soul) {
    soul.memories = ArrayList()
    soul.bonds = ArrayList()
    soul.languages = IntArray(0)
    soul.known = LongArray(KNOWN)
    soul.skill = ByteArray(s.tree.nodes.size)
    soul.phenomena = 0
    soul.bestSeen = ByteArray(SENSES)
    soul.bestHandled = ByteArray(SENSES)
    soul.experience = ShortArray(Counter.entries.size)
    soul.did = ShortArray(deeds(s))
}

/** Values of `Humans.did` for one person. */
private fun deeds(s: SimState): Int = Instinct.entries.size + s.tree.actions.size

private fun soulWith(s: SimState, id: Int): Soul? {
    if (id < 0) return null
    for (i in s.souls.indices) if (s.souls[i].id == id) return s.souls[i]
    return null
}
