package game.perpetual.core.humans

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import kotlin.math.abs
import kotlin.math.max

/** In [MemorySystem]'s `groupOf`: not this person's turn. */
private const val NOT_NOW = -2

/** In [MemorySystem]'s `groupOf`: their turn, and no settlement to share it with. */
private const val ALONE = -1

/**
 * Turns events into memories, and keeps the bonds of the living (spec 4.10, 4.15, 4.17). It runs once a tick, after the perpetual
 * system. In order: the events of the tick; the deaths (witnesses, then the bonds of the dead, then their minds); the chance
 * encounters, bond drift and partnerships of those whose turn it is; the fading of the ordinary memories of those born on this day of
 * the year.
 *
 * Each tick takes every living person's [Mind] out of `SimState.minds` once, into [mindAt], by going through the entries: that boxes
 * nothing. Whatever goes over many people reads [mindAt].
 */
class MemorySystem : SimSystem {
    override val name: String get() = "memory"

    // Scratch space, written from the start each tick. Nothing in it is kept from one tick to the next.
    private val deaths = ArrayList<SimEvent>()

    /** The dead ids, sorted; each holds `id shl 32 or index into deaths`. */
    private var deathKeys = LongArray(0)

    /** The mind of each living slot this tick, null for none. */
    private var mindAt = arrayOfNulls<Mind>(0)

    /** For each slot, the index in `settlements` of the group that has its turn with it, or [ALONE] or [NOT_NOW]. */
    private var groupOf = IntArray(0)
    private var members = IntArray(0)
    private var groupStart = IntArray(0)
    private var cursor = IntArray(0)

    /** The living by block: a list through [blockNext] for each block, made when a tick first needs it. */
    private var blockHead = IntArray(0)
    private var blockNext = IntArray(0)
    private var blocksMade = false

    override fun update(state: SimState, ctx: SimContext) {
        val events = state.events
        val raised = events.size
        val h = state.humans
        val n = h.count
        ensureScratch(n, state.settlements.size)
        blocksMade = false
        collectDeaths(events)

        java.util.Arrays.fill(mindAt, 0, n, null)
        // Walked as the map gives them: putting the ids in order first would allocate on every tick
        for ((id, mind) in state.minds) { // order-free: each mind is stored by its owner's slot
            val slot = h.slotOf(id)
            if (slot >= 0) mindAt[slot] = mind
        }

        for (i in 0 until raised) handle(state, events[i])
        if (deaths.isNotEmpty()) endDeaths(state)
        takeTurns(state, ctx.rng(Stream.LIFECYCLE))
        fadeOrdinary(state)

        java.util.Arrays.fill(mindAt, 0, n, null)
    }

    // ---- Events (13.4)

    private fun handle(s: SimState, e: SimEvent) {
        when (e.kind) {
            EventKind.BIRTH -> birth(s, e)

            EventKind.REBIRTH, EventKind.INJURY -> gain(s, e.actor, e, e.other, e.otherName, e.tag)

            EventKind.DISCOVERY, EventKind.FIRST_SIGHT, EventKind.JOURNEY -> gain(s, e.actor, e, -1, null, e.tag)

            // What came along with the gift would fill the 100 memories that someone without a soul can have
            EventKind.GIFT -> if (e.other < 0 || hasSoul(s, e.actor)) gain(s, e.actor, e, -1, null, e.tag)

            EventKind.LESSON -> {
                gain(s, e.actor, e, e.other, e.otherName, e.tag)
                if (e.other >= 0) gain(s, e.other, e, e.actor, e.actorName, e.tag)
            }

            // Calm is the end of a disaster, which nobody suffers from
            EventKind.DISASTER -> if (e.tag != DisasterKind.CALM.name) disaster(s, e)

            EventKind.RECORD_LOST, EventKind.KNOWLEDGE_LOST -> lost(s, e)

            // DEATH is read by endDeaths. The rest make no memory: 4.15 has no row for them.
            else -> Unit
        }
    }

    private fun hasSoul(s: SimState, id: Int): Boolean = s.humans.slotOf(id).let { it >= 0 && s.humans.soul[it] >= 0 }

    /**
     * The parents remember the child; a family bond of 60 joins parent and child. Someone who died on this day still takes part, so
     * that their death is then remembered as that of a parent or a child. The father is read from the child, so only a living
     * child's father is known.
     */
    private fun birth(s: SimState, e: SimEvent) {
        val child = e.actor
        val mother = e.other
        val cs = s.humans.slotOf(child)
        val father = if (cs >= 0) s.humans.father[cs] else -1
        gain(s, mother, e, child, e.actorName, null)
        gain(s, father, e, child, e.actorName, null)
        val childMind = mindToLink(s, child) ?: return
        linkParent(s, mother, child, childMind)
        linkParent(s, father, child, childMind)
    }

    private fun linkParent(s: SimState, parent: Int, child: Int, childMind: Mind) {
        val parentMind = mindToLink(s, parent) ?: return
        linkFamily(s, parentMind, childMind, parent, child, BondKind.CHILD, BondKind.PARENT)
    }

    /** The mind of someone who is alive, or who died on this day and still has one. */
    private fun mindToLink(s: SimState, id: Int): Mind? {
        val slot = s.humans.slotOf(id)
        if (slot >= 0) return mindAtSlot(s, slot)
        return if (deathIndexOf(id) >= 0) s.minds[id] else null
    }

    /** Everyone within the radius of a disaster, or everyone when the radius is -1 (the whole world). */
    private fun disaster(s: SimState, e: SimEvent) {
        val radius = e.other
        if (radius >= 0 && e.tile < 0) return
        val h = s.humans
        val side = s.world.side
        for (slot in 0 until h.count) {
            if (radius >= 0 && chebyshev(h.tile[slot], e.tile, side) > radius) continue
            gainAt(s, slot, e, -1, null, e.tag)
        }
    }

    /** A record or knowledge that is lost is remembered by the people in the block where it was (4.15). Without a tile, by nobody. */
    private fun lost(s: SimState, e: SimEvent) {
        if (e.tile < 0) return
        var slot = firstInBlock(s, e.tile)
        while (slot >= 0) {
            gainAt(s, slot, e, -1, null, e.tag)
            slot = blockNext[slot]
        }
    }

    /**
     * Gives [id] the memory of [e]. Someone who died earlier this tick has their memories in their soul (7.1), so a memory raised
     * before the death goes to the soul. Anyone else who is not alive gets nothing.
     */
    private fun gain(s: SimState, id: Int, e: SimEvent, other: Int, otherName: String?, tag: String?) {
        if (id < 0) return
        val slot = s.humans.slotOf(id)
        if (slot >= 0) {
            gainAt(s, slot, e, other, otherName, tag)
            return
        }
        val soul = soulOfDead(s, id) ?: return
        soul.memories.add(memoryFor(e, other, e.tile, otherName, tag) ?: return)
    }

    /** Gives the living person of [slot] the memory of [e], with the starting weight and feeling of its kind. */
    private fun gainAt(s: SimState, slot: Int, e: SimEvent, other: Int, otherName: String?, tag: String?) {
        // The tile of the event, or else where they stand
        val tile = if (e.tile >= 0) e.tile else s.humans.tile[slot]
        give(s, slot, memoryFor(e, other, tile, otherName, tag) ?: return)
    }

    private fun memoryFor(e: SimEvent, other: Int, tile: Int, otherName: String?, tag: String?): Memory? {
        val start = memoryStart(e.kind) ?: return null
        return Memory(e.tick, e.kind, other, tile, tag, start.feeling.toByte(), start.weight, otherName)
    }

    private fun give(s: SimState, slot: Int, m: Memory) = keep(mindAtSlot(s, slot), s.humans.soul[slot], m)

    private fun mindAtSlot(s: SimState, slot: Int): Mind = mindAt[slot] ?: mindOf(s, s.humans.id[slot]).also { mindAt[slot] = it }

    private fun soulOfDead(s: SimState, id: Int): Soul? {
        val k = deathIndexOf(id)
        if (k < 0) return null
        val soulId = deaths[k].other
        if (soulId < 0) return null
        for (i in s.souls.indices) if (s.souls[i].id == soulId) return s.souls[i]
        return null
    }

    // ---- Deaths (4.15, 13)

    /** Takes this tick's deaths, and sorts their ids for the lookups. */
    private fun collectDeaths(events: List<SimEvent>) {
        deaths.clear()
        for (i in events.indices) {
            val e = events[i]
            if (e.kind == EventKind.DEATH && e.actor >= 0) deaths += e
        }
        val n = deaths.size
        if (deathKeys.size < n) deathKeys = LongArray(n)
        for (i in 0 until n) deathKeys[i] = (deaths[i].actor.toLong() shl 32) or i.toLong()
        java.util.Arrays.sort(deathKeys, 0, n)
    }

    /** The index in [deaths] of the dead person [id], or -1. */
    private fun deathIndexOf(id: Int): Int {
        if (id < 0) return -1
        var lo = 0
        var hi = deaths.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val key = deathKeys[mid]
            val midId = (key ushr 32).toInt()
            if (midId == id) return (key and 0xFFFFFFFFL).toInt()
            if (midId < id) lo = mid + 1 else hi = mid - 1
        }
        return -1
    }

    /**
     * For each death: the living in its block who have no bond to the dead remember it as witnesses; then each living person the dead
     * held a bond with remembers it as theirs, and loses the bond. The dead's own lists are left as they are. When every death is
     * done, the minds of the dead are removed: `kill` leaves them for this.
     */
    private fun endDeaths(s: SimState) {
        for (i in deaths.indices) {
            witnesses(s, deaths[i])
            endBonds(s, deaths[i])
        }
        for (i in deaths.indices) s.minds.remove(deaths[i].actor)
    }

    private fun witnesses(s: SimState, e: SimEvent) {
        if (e.tile < 0) return
        var slot = firstInBlock(s, e.tile)
        while (slot >= 0) {
            val bonds = mindAt[slot]?.bonds
            if (bonds == null || bondIn(bonds, e.actor) == null) gainAt(s, slot, e, e.actor, e.actorName, e.tag)
            slot = blockNext[slot]
        }
    }

    private fun endBonds(s: SimState, e: SimEvent) {
        val own = s.minds[e.actor]?.bonds ?: return
        for (i in own.indices) {
            val slot = s.humans.slotOf(own[i].other)
            if (slot < 0) continue
            val theirs = mindAt[slot]?.bonds ?: continue
            val entry = bondIn(theirs, e.actor) ?: continue
            // The kind of the survivor's entry says what the dead was to them: CHILD:HUNGER is "my child died of hunger"
            val tag = if (e.tag == null) null else entry.kind.name + ":" + e.tag
            val feeling = bondedDeathFeeling(entry.strength)
            val weight = bondedDeathWeight(entry.strength)
            theirs.remove(entry)
            give(s, slot, Memory(e.tick, EventKind.DEATH, e.actor, e.tile, tag, feeling, weight, e.actorName))
        }
    }

    // ---- Turns: encounters, drift and partnerships (4.10, 4.17)

    /**
     * Every person has a turn each [MemoryRates.TURN_DAYS] ticks: with the whole of their settlement, or on their own when they have
     * none. A settlement's turn is the encounters of its members, then the drift of the bonds between them, then its partnerships.
     */
    private fun takeTurns(s: SimState, rng: Rng) {
        val h = s.humans
        val n = h.count
        if (n == 0) return
        val groups = s.settlements.size
        val day = s.tick % MemoryRates.TURN_DAYS

        java.util.Arrays.fill(groupStart, 0, groups + 1, 0)
        for (slot in 0 until n) {
            val home = h.settlement[slot]
            val turnOf = if (home >= 0) home else h.id[slot]
            val group = when {
                turnOf % MemoryRates.TURN_DAYS != day -> NOT_NOW
                home >= 0 -> indexOfSettlement(s, home)
                else -> ALONE
            }
            groupOf[slot] = group
            if (group >= 0) groupStart[group + 1]++
        }
        for (g in 1..groups) groupStart[g] += groupStart[g - 1]
        for (g in 0 until groups) cursor[g] = groupStart[g]
        for (slot in 0 until n) {
            val g = groupOf[slot]
            if (g >= 0) members[cursor[g]++] = slot
        }

        for (g in 0 until groups) {
            val from = groupStart[g]
            val to = groupStart[g + 1]
            encounters(s, rng, from, to)
            for (k in from until to) drift(s, members[k])
            for (k in from until to) court(s, rng, members[k])
        }
        for (slot in 0 until n) if (groupOf[slot] == ALONE) court(s, rng, slot)
    }

    /** Each member has a chance to meet another, which makes a friend bond of strength 0 if there is none and there is room. */
    private fun encounters(s: SimState, rng: Rng, from: Int, to: Int) {
        val size = to - from
        if (size < 2) return
        for (k in 0 until size) {
            if (!rng.chance(MemoryRates.ENCOUNTER_CHANCE)) continue
            val r = rng.int(size - 1)
            val a = members[from + k]
            val b = members[from + if (r >= k) r + 1 else r]
            meet(s, mindAtSlot(s, a), mindAtSlot(s, b), s.humans.id[a], s.humans.id[b], 0f)
        }
    }

    /**
     * Moves the bonds of [slot] with members of their settlement. The other side gets the same change on the same turn, from its own
     * entry, so the two stay equal.
     */
    private fun drift(s: SimState, slot: Int) {
        val h = s.humans
        val bonds = mindAt[slot]?.bonds ?: return
        val home = h.settlement[slot]
        val own = h.traits[slot * Trait.entries.size + Trait.SOCIABILITY.ordinal]
        for (i in bonds.indices) {
            val b = bonds[i]
            val q = h.slotOf(b.other)
            if (q < 0 || h.settlement[q] != home) continue
            val both = own + h.traits[q * Trait.entries.size + Trait.SOCIABILITY.ordinal]
            b.strength = clampBond(b.strength + MemoryRates.DRIFT_PER_SOCIABILITY * both / 2f)
        }
    }

    /**
     * A woman who may take a partner rolls for each man she may partner with, in the order of her bonds, until one succeeds. Only the
     * woman's turn rolls.
     */
    private fun court(s: SimState, rng: Rng, slot: Int) {
        val h = s.humans
        if (h.sex[slot].toInt() != Sex.F.ordinal || !isAdult(h, slot, s.tick)) return
        val bonds = mindAt[slot]?.bonds ?: return
        if (hasPartner(bonds)) return
        for (i in bonds.indices) {
            val b = bonds[i]
            if (b.kind != BondKind.FRIEND || b.strength <= MemoryRates.PARTNER_BOND) continue
            val q = h.slotOf(b.other)
            if (q < 0 || h.sex[q] == h.sex[slot] || !isAdult(h, q, s.tick) || related(h, slot, q)) continue
            val theirs = mindAt[q]?.bonds ?: continue
            if (hasPartner(theirs)) continue
            val back = bondIn(theirs, h.id[slot]) ?: continue
            if (!rng.chance(MemoryRates.PARTNER_CHANCE)) continue
            b.kind = BondKind.PARTNER
            back.kind = BondKind.PARTNER
            raisePartnership(s, slot, q)
            return
        }
    }

    private fun hasPartner(bonds: List<Bond>): Boolean {
        for (i in bonds.indices) if (bonds[i].kind == BondKind.PARTNER) return true
        return false
    }

    private fun raisePartnership(s: SimState, a: Int, b: Int) {
        val h = s.humans
        val at = h.tile[a]
        val e = SimEvent(s.tick, EventKind.PARTNERED, h.id[a], h.id[b], at, actorName = h.name[a], otherName = h.name[b])
        s.events += e
        gainAt(s, a, e, h.id[b], h.name[b], null)
        gainAt(s, b, e, h.id[a], h.name[a], null)
    }

    // ---- Once a year each

    /**
     * Ordinary memories fade by `3 × (1.5 − memory)` once a year, on the days that are a whole number of years after their owner's
     * birth, unless they weigh 90 or more. Perpetuals' memories do not fade.
     */
    private fun fadeOrdinary(s: SimState) {
        val h = s.humans
        for (slot in 0 until h.count) {
            val age = s.tick - h.bornTick[slot]
            if (age <= 0 || age % Limits.DAYS_PER_YEAR != 0 || h.soul[slot] >= 0) continue
            val list = mindAt[slot]?.memories ?: continue
            val memory = h.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal]
            val fade = MemoryRates.FADE_BASE * (MemoryRates.FADE_CENTRE - memory)
            for (i in list.indices) {
                val m = list[i]
                if (m.weight < MemoryRates.FADE_EXEMPT_WEIGHT) m.weight = max(0f, m.weight - fade)
            }
        }
    }

    // ---- Helpers

    private fun ensureScratch(n: Int, groups: Int) {
        if (mindAt.size < n) mindAt = arrayOfNulls(n)
        if (groupOf.size < n) groupOf = IntArray(n)
        if (members.size < n) members = IntArray(n)
        if (blockNext.size < n) blockNext = IntArray(n)
        if (groupStart.size < groups + 1) groupStart = IntArray(groups + 1)
        if (cursor.size < groups) cursor = IntArray(groups)
    }

    /** The first living slot in the block of [tile], or -1; the next one is in [blockNext]. */
    private fun firstInBlock(s: SimState, tile: Int): Int {
        val side = s.world.side
        val perRow = (side + Limits.BLOCK - 1) / Limits.BLOCK
        if (!blocksMade) {
            val blocks = perRow * perRow
            if (blockHead.size < blocks) blockHead = IntArray(blocks)
            java.util.Arrays.fill(blockHead, 0, blocks, -1)
            val h = s.humans
            for (slot in 0 until h.count) {
                val block = blockOf(h.tile[slot], side, perRow)
                blockNext[slot] = blockHead[block]
                blockHead[block] = slot
            }
            blocksMade = true
        }
        return blockHead[blockOf(tile, side, perRow)]
    }

    /** The index in `settlements` of the settlement [id], or -1. The list is in id order. */
    private fun indexOfSettlement(s: SimState, id: Int): Int {
        val list = s.settlements
        var lo = 0
        var hi = list.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val found = list[mid].id
            if (found == id) return mid
            if (found < id) lo = mid + 1 else hi = mid - 1
        }
        return -1
    }

    private fun isAdult(h: Humans, slot: Int, tick: Int): Boolean =
        tick - h.bornTick[slot] >= MemoryRates.ADULT_YEARS * Limits.DAYS_PER_YEAR

    /** Parent and child, or siblings (a shared mother or father), in the present life (7.4). */
    private fun related(h: Humans, a: Int, b: Int): Boolean {
        val ida = h.id[a]
        val idb = h.id[b]
        if (h.mother[a] == idb || h.father[a] == idb || h.mother[b] == ida || h.father[b] == ida) return true
        val ma = h.mother[a]
        val fa = h.father[a]
        return (ma >= 0 && ma == h.mother[b]) || (fa >= 0 && fa == h.father[b])
    }

    private fun blockOf(tile: Int, side: Int, perRow: Int): Int = (tile / side / Limits.BLOCK) * perRow + (tile % side) / Limits.BLOCK

    private fun chebyshev(a: Int, b: Int, side: Int): Int = max(abs(a % side - b % side), abs(a / side - b / side))
}
