package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * The animals by the tile they stand on, and the tame ones by their settlement, read once a day: animals move only between days. One
 * that is removed or tamed during the day is passed over, and a new id is noticed.
 */
internal class AnimalMap(private val tally: Tally) {
    private var readAt = -1

    /** The next id that the state had when last looked at. New animals take new ids. */
    private var seen = 0

    // The animals that were on tile t are `ids` from `first[t]` until `first[t + 1]`, so a row of tiles lies together. Which of them
    // live in water and which are mild enough to tame stays so for the day
    private var first = IntArray(1)
    private var next = IntArray(0)
    private var ids = IntArray(0)
    private var slots = IntArray(0)
    private var kinds = ByteArray(0)

    /** How many wild animals there were on land and in water when read. */
    private var wildLand = 0
    private var wildWater = 0

    // By settlement position, the ids of its tame animals
    private var herds = arrayOfNulls<IntArray>(0)
    private var herdSizes = IntArray(0)
    private var sorting = LongArray(0)

    /** What is nearest each tile, by the kind of question. */
    private val prey = Kept(tally, 2 * QUESTIONS)

    // The last answer to each kind of question
    private val lastFrom = IntArray(QUESTIONS)
    private val lastStamp = IntArray(QUESTIONS)
    private val lastSlot = IntArray(QUESTIONS)
    private val lastId = IntArray(QUESTIONS)

    /** By tile: the fish for which a shore was looked for, and the shore. */
    private val shores = Kept(tally, 2)

    /** True if animals were added since the last look. With [anew] it only notes where the ids stand. */
    fun notice(s: SimState, anew: Boolean): Boolean {
        var added = false
        if (!anew) for (id in seen until s.nextId) if (s.animals.slotOf(id) >= 0) added = true
        seen = s.nextId
        return added
    }

    private fun read(s: SimState) {
        if (readAt == tally.index) return
        readAt = tally.index
        val animals = s.animals
        val count = animals.count
        val tiles = s.world.tiles
        if (first.size < tiles + 1) {
            first = IntArray(tiles + 1)
            next = IntArray(tiles + 1)
        }
        if (ids.size < count) {
            val room = maxOf(count, minOf(Limits.MAX_ANIMALS, count * 2))
            ids = IntArray(room)
            slots = IntArray(room)
            kinds = ByteArray(room)
            sorting = LongArray(room)
        }
        val towns = s.settlements.size
        if (herdSizes.size < towns) {
            herds = herds.copyOf(towns * 2)
            herdSizes = IntArray(towns * 2)
        }
        first.fill(0, 0, tiles + 1)
        for (slot in 0 until count) first[animals.tile[slot] + 1]++
        for (i in 1..tiles) first[i] += first[i - 1]
        first.copyInto(next, 0, 0, tiles)
        herdSizes.fill(0)
        wildLand = 0
        wildWater = 0
        var tame = 0
        for (slot in 0 until count) {
            val at = next[animals.tile[slot]]++
            val water = s.animalSpecies[animals.species[slot].toInt() and 0xFF].habitat == Habitat.WATER
            val mild = animals.temper[slot] <= LifeModeRates.TAMABLE_TEMPER
            ids[at] = animals.id[slot]
            slots[at] = slot
            kinds[at] = ((if (water) WATER else 0) or (if (mild) MILD else 0)).toByte()
            val owner = animals.owner[slot]
            if (owner < 0) {
                if (water) wildWater++ else wildLand++
                continue
            }
            val g = tally.position(s, owner)
            if (g >= 0) sorting[tame++] = keyOf(g, animals.id[slot])
        }
        sortLongs(sorting, tame)
        for (i in 0 until tame) addToHerd((sorting[i] ushr Int.SIZE_BITS).toInt(), sorting[i].toInt())
    }

    fun herdSize(s: SimState, g: Int): Int {
        read(s)
        return herdSizes[g]
    }

    /** The id of the [i]th tame animal of the settlement at [g], in the order of the ids, those tamed today last. */
    fun herdAt(g: Int, i: Int): Int = checkNotNull(herds[g])[i]

    fun addToHerd(g: Int, id: Int) {
        var herd = herds[g]
        val size = herdSizes[g]
        if (herd == null || size == herd.size) {
            herd = herd?.copyOf(size * 2) ?: IntArray(FIRST_ROOM)
            herds[g] = herd
        }
        herd[size] = id
        herdSizes[g] = size + 1
    }

    /** Whether the animal [id] lives and belongs to nobody. */
    fun isWild(s: SimState, id: Int): Boolean = isFree(s, s.animals.slotOf(id))

    private fun isFree(s: SimState, slot: Int): Boolean = slot >= 0 && s.animals.health[slot] > 0f && s.animals.owner[slot] < 0

    /**
     * The lowest id below [best], or any below -1, among the animals that were on the tiles [from] to [to] of a row, live wild and
     * have the [kind] under [mask]. Else [best].
     */
    private fun lowest(s: SimState, from: TileIndex, to: TileIndex, mask: Int, kind: Int, best: Int): Int {
        var found = best
        for (i in first[from] until first[to + 1]) {
            val id = ids[i]
            if (kinds[i].toInt() and mask != kind || (found >= 0 && id >= found)) continue
            // Few move from their slot
            val was = slots[i]
            val slot = if (was < s.animals.count && s.animals.id[was] == id) was else s.animals.slotOf(id)
            if (isFree(s, slot)) found = id
        }
        return found
    }

    /** The nearest wild animal to hunt on land within a day's walk, as its slot, -1 for none. */
    fun landPrey(s: SimState, from: TileIndex): Int =
        kept(s, from, LAND) { nearest(s, from, LifeModeRates.HUNT_RANGE, water = false, tame = false) }

    /** The nearest wild fish within [LifeModeRates.FISH_RANGE], or with [far] within a day's walk more. */
    fun fish(s: SimState, from: TileIndex, far: Boolean): Int {
        val range = LifeModeRates.FISH_RANGE + if (far) LifeModeRates.HUNT_RANGE else 0
        return kept(s, from, if (far) FISH_FAR else FISH) { nearest(s, from, range, water = true, tame = false) }
    }

    /** The nearest wild land animal that is mild enough to tame. */
    fun tamable(s: SimState, from: TileIndex): Int =
        kept(s, from, TAME) { nearest(s, from, LifeModeRates.TAME_RANGE, water = false, tame = true) }

    /**
     * A shore within a day's walk of [from] that is within [LifeModeRates.FISH_RANGE] of the fish in slot [fish], which the caller
     * has just found from there. -1 for none.
     */
    fun shore(s: SimState, from: TileIndex, fish: Int): TileIndex {
        val id = s.animals.id[fish]
        if (shores.get(from, FOR_FISH) != id) {
            val side = s.world.side
            val water = s.animals.tile[fish]
            val tile = nearestTile(side, from, LifeModeRates.HUNT_RANGE) {
                isLand(s, it) && tilesBetween(side, it, water) <= LifeModeRates.FISH_RANGE
            }
            shores.put(from, FOR_FISH, id)
            shores.put(from, SHORE, tile)
        }
        return shores.get(from, SHORE)
    }

    /**
     * The slot of the animal that [look] found today for this question, looked for again only if it is no longer there and wild.
     * What kind it is and where it goes stay the same for a day. The id is kept, and beside it the slot, which seldom changes.
     */
    private inline fun kept(s: SimState, from: TileIndex, question: Int, look: () -> Int): Int {
        read(s)
        // The actions of a mode ask the same of the same place one after another
        if (lastFrom[question] == from && lastStamp[question] == tally.stamp) {
            val slot = lastSlot[question]
            if (slot < 0 || (slot < s.animals.count && s.animals.id[slot] == lastId[question] && isFree(s, slot))) return slot
        }
        val slot = keptByTile(s, from, question, look)
        lastFrom[question] = from
        lastStamp[question] = tally.stamp
        lastSlot[question] = slot
        lastId[question] = if (slot < 0) -1 else s.animals.id[slot]
        return slot
    }

    private inline fun keptByTile(s: SimState, from: TileIndex, question: Int, look: () -> Int): Int {
        val id = prey.get(from, question)
        if (id != UNKNOWN) {
            if (id < 0) return -1
            val was = prey.get(from, QUESTIONS + question)
            val slot = if (was < s.animals.count && s.animals.id[was] == id) was else s.animals.slotOf(id)
            if (isFree(s, slot)) return slot
        }
        val found = look()
        val slot = s.animals.slotOf(found)
        prey.put(from, question, found)
        prey.put(from, QUESTIONS + question, slot)
        return slot
    }

    /** Ring by ring from [from], the lowest id of the first ring that has one. */
    private fun nearest(s: SimState, from: TileIndex, range: Int, water: Boolean, tame: Boolean): Int {
        if ((if (water) wildWater else wildLand) == 0) return -1
        val side = s.world.side
        val x = from % side
        val y = from / side
        val mask = if (tame) WATER or MILD else WATER
        val kind = if (water) {
            WATER
        } else if (tame) {
            MILD
        } else {
            0
        }
        for (ring in 0..range) {
            var best = -1
            val left = maxOf(0, x - ring)
            val right = minOf(side - 1, x + ring)
            for (ny in maxOf(0, y - ring)..minOf(side - 1, y + ring)) {
                val row = ny * side
                if (ny == y - ring || ny == y + ring) {
                    best = lowest(s, row + left, row + right, mask, kind, best)
                } else {
                    // Only the two ends of the rows between the top and the bottom are on the ring
                    if (x - ring >= 0) best = lowest(s, row + left, row + left, mask, kind, best)
                    if (x + ring < side) best = lowest(s, row + right, row + right, mask, kind, best)
                }
            }
            if (best >= 0) return best
        }
        return -1
    }

    /** The wild land animal of the lowest id within [range] of [from], -1 for none. */
    fun lowestLand(s: SimState, from: TileIndex, range: Int): Int {
        read(s)
        if (wildLand == 0) return -1
        val side = s.world.side
        val x = from % side
        val y = from / side
        var best = -1
        for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
            best = lowest(s, ny * side + maxOf(0, x - range), ny * side + minOf(side - 1, x + range), WATER, 0, best)
        }
        return best
    }

    private companion object {
        const val WATER = 1
        const val MILD = 2
        const val LAND = 0
        const val FISH = 1
        const val FISH_FAR = 2
        const val TAME = 3
        const val QUESTIONS = 4
        const val FOR_FISH = 0
        const val SHORE = 1
        const val FIRST_ROOM = 8
    }
}
