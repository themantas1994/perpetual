package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import java.lang.ref.WeakReference

/**
 * What the rules count during one day: who lives in each settlement, where the animals are, and what has been seen to already. All
 * of it is read from the state or starts empty on each new day, so nothing has to be saved.
 */
internal class Tally {
    private var state = WeakReference<SimState>(null)
    private var tick = -1

    // Members: those of the settlement at position g are `slots` from `start[g]` until `start[g + 1]`
    private var people = -1
    private var towns = -1
    private var start = IntArray(1)
    private var slots = IntArray(0)

    // Animals by block, those of block b are `ids` from `first[b]` until `first[b + 1]`
    private var animalsOf = -1
    private var first = IntArray(1)
    private var ids = IntArray(0)
    private var blocks = 0

    /** By settlement id, the tame animals in the order of their ids. */
    private val herds = mutableMapOf<Int, MutableList<Int>>()

    /** By settlement id: tame animals that a herder has seen to today, and women near birth who have a midwife. */
    val kept = mutableMapOf<Int, Int>()
    val midwives = mutableMapOf<Int, Int>()

    private val done = mutableSetOf<Long>()

    /** By settlement and what is looked for: the nearest tile found today, -1 for none. */
    private val found = mutableMapOf<Long, Int>()

    /** Whether [what] was done today for [who], a settlement or a person. */
    fun isDone(s: SimState, who: Int, what: Int): Boolean {
        today(s)
        return key(who, what) in done
    }

    fun setDone(s: SimState, who: Int, what: Int) {
        today(s)
        done += key(who, what)
    }

    fun today(s: SimState) {
        if (state.get() === s && tick == s.tick) return
        state = WeakReference(s)
        tick = s.tick
        people = -1
        animalsOf = -1
        done.clear()
        found.clear()
        kept.clear()
        midwives.clear()
    }

    /**
     * The tile that [look] found today for [what] near [who], looked for again only if it no longer [holds]. What is taken from
     * the land can only make tiles stop holding, so this is what a new look would find.
     */
    inline fun nearest(s: SimState, who: Int, what: Int, holds: (Int) -> Boolean, look: () -> Int): Int {
        val before = foundBefore(s, who, what)
        if (before != null && (before < 0 || holds(before))) return before
        return look().also { keepFound(who, what, it) }
    }

    fun foundBefore(s: SimState, who: Int, what: Int): Int? {
        today(s)
        return found[key(who, what)]
    }

    fun keepFound(who: Int, what: Int, tile: Int) {
        found[key(who, what)] = tile
    }

    private fun key(who: Int, what: Int): Long = (who.toLong() shl Int.SIZE_BITS) or what.toLong()

    // ---- People

    /** How many live in the settlement [id]. */
    fun members(s: SimState, id: Int): Int {
        val g = position(s, id)
        return if (g < 0) 0 else start[g + 1] - start[g]
    }

    /** Calls [with] for the slot of each member of the settlement [id]. */
    inline fun forMembers(s: SimState, id: Int, with: (Int) -> Unit) {
        val g = position(s, id)
        if (g < 0) return
        for (i in startOf(g) until startOf(g + 1)) with(slotAt(i))
    }

    fun startOf(g: Int): Int = start[g]

    fun slotAt(i: Int): Int = slots[i]

    fun position(s: SimState, id: Int): Int {
        today(s)
        if (people != s.humans.count || towns != s.settlements.size) readMembers(s)
        val at = s.settlements.binarySearchBy(id) { it.id }
        return if (at < 0) -1 else at
    }

    private fun readMembers(s: SimState) {
        val h = s.humans
        people = h.count
        towns = s.settlements.size
        start = IntArray(towns + 1)
        if (slots.size < people) slots = IntArray(minOf(Limits.MAX_HUMANS, people * 2).coerceAtLeast(people))
        val of = IntArray(people) { slot ->
            val at = if (h.settlement[slot] < 0) -1 else s.settlements.binarySearchBy(h.settlement[slot]) { it.id }
            if (at >= 0) start[at + 1]++
            at
        }
        for (g in 0 until towns) start[g + 1] += start[g]
        val next = start.copyOf()
        for (slot in 0 until people) if (of[slot] >= 0) slots[next[of[slot]]++] = slot
    }

    // ---- Animals

    /**
     * Calls [with] for the slot of each living animal at most [range] tiles from [from]. One that was removed today is passed over,
     * and one added with a new id is seen.
     */
    fun forAnimals(s: SimState, from: Int, range: Int, with: (Int) -> Unit) {
        readAnimals(s)
        val side = s.world.side
        val x = from % side
        val y = from / side
        for (by in maxOf(0, y - range) / Limits.BLOCK..minOf(side - 1, y + range) / Limits.BLOCK) {
            for (bx in maxOf(0, x - range) / Limits.BLOCK..minOf(side - 1, x + range) / Limits.BLOCK) {
                val b = by * blocks + bx
                for (i in first[b] until first[b + 1]) {
                    val slot = s.animals.slotOf(ids[i])
                    if (slot < 0 || s.animals.health[slot] <= 0f) continue
                    if (tilesBetween(side, from, s.animals.tile[slot]) <= range) with(slot)
                }
            }
        }
    }

    /** The tame animals of the settlement [id], which the caller adds to when one is tamed. */
    fun herd(s: SimState, id: Int): MutableList<Int> {
        readAnimals(s)
        return herds.getOrPut(id) { ArrayList() }
    }

    private fun readAnimals(s: SimState) {
        today(s)
        // New animals take new ids, so the next id tells that there may be some
        if (animalsOf == s.nextId) return
        animalsOf = s.nextId
        val animals = s.animals
        val side = s.world.side
        blocks = (side + Limits.BLOCK - 1) / Limits.BLOCK
        first = IntArray(blocks * blocks + 1)
        if (ids.size < animals.count) ids = IntArray(minOf(Limits.MAX_ANIMALS, animals.count * 2).coerceAtLeast(animals.count))
        for (slot in 0 until animals.count) first[blockOf(side, animals.tile[slot]) + 1]++
        for (b in 1..blocks * blocks) first[b] += first[b - 1]
        val next = first.copyOf()
        herds.clear()
        for (slot in 0 until animals.count) {
            ids[next[blockOf(side, animals.tile[slot])]++] = animals.id[slot]
            if (animals.owner[slot] >= 0) herds.getOrPut(animals.owner[slot]) { ArrayList() } += animals.id[slot]
        }
        herds.values.forEach { it.sort() }
    }

    private fun blockOf(side: Int, tile: Int): Int = tile / side / Limits.BLOCK * blocks + tile % side / Limits.BLOCK
}
