package game.perpetual.core.humans

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import kotlin.math.abs
import kotlin.math.max

/**
 * Turns events into memories, and keeps the bonds of the living (spec 4.10, 4.15, 4.17). It runs once a tick, after the perpetual
 * system. In order: the events of the tick; the deaths (witnesses, then the bonds to the dead end); the day's chance encounters,
 * bond drift, quarrels and partnerships; once a year the fading of ordinary memories; then souls are kept to their limit.
 *
 * Each tick looks up every living person's [Mind] once, into [mindAt]; the lookups box an Int each, so nothing else looks them up.
 */
class MemorySystem : SimSystem {
    override val name: String get() = "memory"

    // Scratch space, written from the start each tick. Nothing in it is kept from one tick to the next.
    private val deaths = ArrayList<SimEvent>()

    /** The dead ids, sorted; each holds `id shl 32 or index into deaths`. */
    private var deathKeys = LongArray(0)

    /** The mind of each living slot this tick, null for none. */
    private var mindAt = arrayOfNulls<Mind>(0)

    /** Whether each living slot has a partner this tick. */
    private var partnered = BooleanArray(0)
    private var groupOf = IntArray(0)
    private var members = IntArray(0)
    private var groupStart = IntArray(0)
    private var cursor = IntArray(0)
    private var blockHead = IntArray(0)
    private var blockNext = IntArray(0)

    override fun update(state: SimState, ctx: SimContext) {
        val events = state.events
        val raised = events.size
        collectDeaths(events)
        for (i in 0 until raised) handle(state, events[i])

        val h = state.humans
        val n = h.count
        ensureScratch(n, state.settlements.size)
        for (slot in 0 until n) mindAt[slot] = state.minds[h.id[slot]]
        if (deaths.isNotEmpty()) endDeaths(state)
        daily(state, ctx.rng(Stream.LIFECYCLE))
        java.util.Arrays.fill(mindAt, 0, n, null)

        if (state.tick > 0 && state.tick % Limits.DAYS_PER_YEAR == 0) fadeOrdinary(state)
        for (soul in state.souls) {
            if (soul.memories.size > MemoryRates.SOUL_MEMORIES) keepLimit(soul.memories, MemoryRates.SOUL_MEMORIES)
        }
    }

    // ---- Events (13.4)

    private fun handle(s: SimState, e: SimEvent) {
        when (e.kind) {
            EventKind.BIRTH -> birth(s, e)

            EventKind.REBIRTH, EventKind.INJURY -> gain(s, e.actor, e, e.other, e.otherName, e.tag)

            EventKind.DISCOVERY, EventKind.GIFT, EventKind.FIRST_SIGHT, EventKind.JOURNEY -> gain(s, e.actor, e, -1, null, e.tag)

            EventKind.LESSON -> {
                gain(s, e.actor, e, e.other, e.otherName, e.tag)
                if (e.other >= 0) gain(s, e.other, e, e.actor, e.actorName, e.tag)
            }

            EventKind.DISASTER -> disaster(s, e)

            // DEATH is read by endDeaths. The rest make no memory: 4.15 names no one to remember them.
            else -> Unit
        }
    }

    /** The parents remember the child; a family bond of 60 joins each parent who is alive to a child who is alive. */
    private fun birth(s: SimState, e: SimEvent) {
        val child = e.actor
        val mother = e.other
        val cs = s.humans.slotOf(child)
        val father = if (cs >= 0) s.humans.father[cs] else -1
        gain(s, mother, e, child, e.actorName, null)
        gain(s, father, e, child, e.actorName, null)
        if (cs >= 0) {
            linkFamily(s, mother, child, BondKind.CHILD, BondKind.PARENT)
            linkFamily(s, father, child, BondKind.CHILD, BondKind.PARENT)
        }
    }

    /** Everyone within the radius of a disaster, or everyone when the radius is -1 (the whole world). */
    private fun disaster(s: SimState, e: SimEvent) {
        val radius = e.other
        if (radius >= 0 && e.tile < 0) return
        val h = s.humans
        val side = s.world.side
        for (slot in 0 until h.count) {
            if (radius >= 0 && chebyshev(h.tile[slot], e.tile, side) > radius) continue
            gain(s, h.id[slot], e, -1, null, e.tag)
        }
    }

    /** Gives [id] the memory of [e] with the starting weight and feeling of its kind. */
    private fun gain(s: SimState, id: Int, e: SimEvent, other: Int, otherName: String?, tag: String?) {
        if (id < 0) return
        val start = memoryStart(e.kind) ?: return
        addMemory(s, id, Memory(e.tick, e.kind, other, placeOf(s, id, e), tag, start.feeling.toByte(), start.weight, otherName))
    }

    /** The tile of the event, or else where [id] stands. */
    private fun placeOf(s: SimState, id: Int, e: SimEvent): Int {
        if (e.tile >= 0) return e.tile
        val slot = s.humans.slotOf(id)
        return if (slot >= 0) s.humans.tile[slot] else -1
    }

    /**
     * Adds a memory to a living person. Someone who died earlier this tick has their memories in their soul (7.1), so a memory
     * raised before the death goes to the soul. Anyone else who is not alive gets nothing.
     */
    private fun addMemory(s: SimState, id: Int, m: Memory) {
        if (s.humans.slotOf(id) >= 0) {
            remember(s, id, m)
            return
        }
        soulOfDead(s, id)?.memories?.add(m)
    }

    private fun soulOfDead(s: SimState, id: Int): Soul? {
        val k = deathIndexOf(id)
        if (k < 0) return null
        val soulId = deaths[k].other
        if (soulId < 0) return null
        for (i in s.souls.indices) if (s.souls[i].id == soulId) return s.souls[i]
        return null
    }

    // ---- Deaths (4.15, 4.17)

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
     * Witnesses first: the living in the dead person's block who had no bond to them. Then every living bond to a dead person ends,
     * and the bonded remember the death with 50 + bond / 2 weight and -bond feeling.
     */
    private fun endDeaths(s: SimState) {
        val h = s.humans
        val side = s.world.side
        val perRow = (side + Limits.BLOCK - 1) / Limits.BLOCK
        val blocks = perRow * perRow
        if (blockHead.size < blocks) blockHead = IntArray(blocks)
        java.util.Arrays.fill(blockHead, 0, blocks, -1)
        for (slot in 0 until h.count) {
            val block = blockOf(h.tile[slot], side, perRow)
            blockNext[slot] = blockHead[block]
            blockHead[block] = slot
        }

        for (k in deaths.indices) {
            val e = deaths[k]
            if (e.tile < 0) continue
            var slot = blockHead[blockOf(e.tile, side, perRow)]
            while (slot >= 0) {
                val bonds = mindAt[slot]?.bonds
                if (bonds == null || bondIn(bonds, e.actor) == null) gain(s, h.id[slot], e, e.actor, e.actorName, e.tag)
                slot = blockNext[slot]
            }
        }

        for (slot in 0 until h.count) {
            val bonds = mindAt[slot]?.bonds ?: continue
            val id = h.id[slot]
            var i = 0
            while (i < bonds.size) {
                val b = bonds[i]
                val k = deathIndexOf(b.other)
                if (k < 0) {
                    i++
                    continue
                }
                val e = deaths[k]
                addMemory(
                    s,
                    id,
                    Memory(
                        e.tick,
                        EventKind.DEATH,
                        b.other,
                        e.tile,
                        e.tag,
                        bondedDeathFeeling(b.strength),
                        bondedDeathWeight(b.strength),
                        e.actorName,
                    ),
                )
                bonds.removeAt(i)
            }
        }
    }

    // ---- The day: encounters, drift, quarrels and partnerships (4.10, 4.17)

    private fun daily(s: SimState, rng: Rng) {
        val h = s.humans
        val n = h.count
        if (n == 0) return
        val groups = s.settlements.size

        // The living grouped by settlement, each group in slot order
        for (slot in 0 until n) groupOf[slot] = indexOfSettlement(s, h.settlement[slot])
        java.util.Arrays.fill(groupStart, 0, groups + 1, 0)
        for (slot in 0 until n) {
            val g = groupOf[slot]
            if (g >= 0) groupStart[g + 1]++
        }
        for (g in 1..groups) groupStart[g] += groupStart[g - 1]
        for (g in 0 until groups) cursor[g] = groupStart[g]
        for (slot in 0 until n) {
            val g = groupOf[slot]
            if (g >= 0) {
                members[cursor[g]] = slot
                cursor[g]++
            }
        }

        encounters(s, rng, groups)

        // Each person's own bonds: drift with settlement mates, and end a quarrelled partnership. The other side of a bond gets the
        // same change from its own turn, so the two directions stay equal.
        for (slot in 0 until n) {
            partnered[slot] = false
            val bonds = mindAt[slot]?.bonds ?: continue
            val home = h.settlement[slot]
            val sociability = h.traits[slot * 8 + Trait.SOCIABILITY.ordinal]
            for (i in bonds.indices) {
                val b = bonds[i]
                if (b.kind == BondKind.PARTNER && b.strength < MemoryRates.QUARREL_BOND) b.kind = BondKind.FRIEND
                if (b.kind == BondKind.PARTNER) partnered[slot] = true
                if (home < 0) continue
                val q = h.slotOf(b.other)
                if (q < 0 || h.settlement[q] != home) continue
                val drift = MemoryRates.DRIFT_PER_SOCIABILITY * (sociability + h.traits[q * 8 + Trait.SOCIABILITY.ordinal]) / 2f
                b.strength = clampBond(b.strength + drift)
            }
        }

        // Then the people without a partner may take one, in slot order
        for (slot in 0 until n) {
            if (!partnered[slot] && mindAt[slot] != null && isAdult(h, slot, s.tick)) tryPartner(s, rng, slot)
        }
    }

    /** Each person with a settlement has a chance encounter with another member of it, which makes a friend bond if there is none. */
    private fun encounters(s: SimState, rng: Rng, groups: Int) {
        val h = s.humans
        for (g in 0 until groups) {
            val from = groupStart[g]
            val size = groupStart[g + 1] - from
            if (size < 2) continue
            for (k in 0 until size) {
                if (!rng.chance(MemoryRates.ENCOUNTER_CHANCE)) continue
                val r = rng.int(size - 1)
                val pos = if (r >= k) r + 1 else r
                val a = members[from + k]
                val b = members[from + pos]
                val ma = mindAt[a] ?: continue
                val mb = mindAt[b] ?: continue
                meet(ma, mb, h.id[a], h.id[b], 0f)
            }
        }
    }

    /** Offers a partnership to the first friend of this adult that is over 40 and eligible; a day's chance of 1%. */
    private fun tryPartner(s: SimState, rng: Rng, slot: Int) {
        val h = s.humans
        val id = h.id[slot]
        val bonds = mindAt[slot]?.bonds ?: return
        for (i in bonds.indices) {
            val b = bonds[i]
            if (b.kind != BondKind.FRIEND || b.strength <= MemoryRates.PARTNER_BOND) continue
            val q = h.slotOf(b.other)
            if (q < 0 || partnered[q] || !isAdult(h, q, s.tick) || h.sex[q] == h.sex[slot] || related(h, slot, q)) continue
            val otherBonds = mindAt[q]?.bonds ?: continue
            if (!rng.chance(MemoryRates.PARTNER_CHANCE)) continue
            b.kind = BondKind.PARTNER
            bondIn(otherBonds, id)?.kind = BondKind.PARTNER
            partnered[slot] = true
            partnered[q] = true
            raisePartnership(s, id, b.other)
            return
        }
    }

    private fun raisePartnership(s: SimState, a: Int, b: Int) {
        val h = s.humans
        val sa = h.slotOf(a)
        val sb = h.slotOf(b)
        val at = h.tile[sa]
        val start = memoryStart(EventKind.PARTNERED) ?: return
        s.events += SimEvent(s.tick, EventKind.PARTNERED, actor = a, other = b, tile = at, actorName = h.name[sa], otherName = h.name[sb])
        addMemory(s, a, Memory(s.tick, EventKind.PARTNERED, b, at, null, start.feeling.toByte(), start.weight, h.name[sb]))
        addMemory(s, b, Memory(s.tick, EventKind.PARTNERED, a, at, null, start.feeling.toByte(), start.weight, h.name[sa]))
    }

    // ---- Once a year

    /** Ordinary memories fade by `3 × (1.5 − memory)` a year, unless they weigh 90 or more. Perpetuals' memories do not fade. */
    private fun fadeOrdinary(s: SimState) {
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.soul[slot] >= 0) continue
            val list = s.minds[h.id[slot]]?.memories ?: continue
            val fade = MemoryRates.FADE_BASE * (MemoryRates.FADE_CENTRE - h.traits[slot * 8 + Trait.MEMORY.ordinal])
            for (i in list.indices) {
                val m = list[i]
                if (m.weight < MemoryRates.FADE_EXEMPT_WEIGHT) m.weight = max(0f, m.weight - fade)
            }
        }
    }

    // ---- Helpers

    private fun ensureScratch(n: Int, groups: Int) {
        if (mindAt.size < n) mindAt = arrayOfNulls(n)
        if (partnered.size < n) partnered = BooleanArray(n)
        if (groupOf.size < n) groupOf = IntArray(n)
        if (members.size < n) members = IntArray(n)
        if (blockNext.size < n) blockNext = IntArray(n)
        if (groupStart.size < groups + 1) groupStart = IntArray(groups + 1)
        if (cursor.size < groups) cursor = IntArray(groups)
    }

    /** The index in `settlements` of the settlement [id], or -1. The list is in id order. */
    private fun indexOfSettlement(s: SimState, id: Int): Int {
        if (id < 0) return -1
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
