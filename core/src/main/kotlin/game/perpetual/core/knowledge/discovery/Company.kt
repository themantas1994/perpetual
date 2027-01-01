package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState

/** Who lives in which settlement and who stands in which block today. Counted anew every day, in arrays that are used again. */
internal class Company {
    private var town = IntArray(0)
    private var block = IntArray(0)

    /** The living members of each settlement, one settlement after the other, then those of none. */
    private var members = IntArray(0)
    private var townStart = IntArray(0)

    /** Food that the members of each settlement eat in a day. */
    private var portions = FloatArray(0)

    /** Those who are here, block by block, and in each block settlement by settlement. */
    private var standing = IntArray(0)
    private var blockStart = IntArray(0)

    /** By place in [standing]: where the people of the next settlement or block begin. */
    private var runEnd = IntArray(0)
    private var fill = IntArray(0)

    fun count(s: SimState) {
        val h = s.humans
        val across = blocksAcross(s.world.side)
        makeRoom(h.count, s.settlements.size, across * across)
        byTown(s, h)
        byBlock(s, h, across)
    }

    /** The position of their settlement in `settlements`, -1 for none and for the dead. */
    fun townOf(slot: Int): Int = town[slot]

    /** Whether they are alive and on this world. */
    fun isHere(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0f && s.humans.awayUntil[slot] <= s.tick

    fun membersFrom(town: Int): Int = townStart[town]

    fun member(at: Int): Int = members[at]

    fun sizeOf(town: Int): Int = townStart[town + 1] - townStart[town]

    fun appetiteOf(town: Int): Float = portions[town]

    /** The block that someone who is here stands in. */
    fun blockOf(slot: Int): Int = block[slot]

    /** How many stand in the block of the person in [slot], themselves included. */
    fun crowdOf(slot: Int): Int = blockStart[block[slot] + 1] - blockStart[block[slot]]

    /** Counts the people of other settlements in the block of the person in [slot], if they are new to each other (spec 5.4). */
    fun greetStrangers(s: SimState, slot: Int) {
        val h = s.humans
        if (hasMetAll(h, slot)) return
        val block = block[slot]
        val own = town[slot]
        var i = blockStart[block]
        while (i < blockStart[block + 1]) {
            val theirs = town[standing[i]]
            if (theirs != own && theirs >= 0) {
                for (at in i until runEnd[i]) if (!hasMet(h, slot, h.id[standing[at]])) meet(s, slot, standing[at])
            }
            i = runEnd[i]
        }
    }

    private fun byTown(s: SimState, h: Humans) {
        val towns = s.settlements.size
        townStart.fill(0)
        portions.fill(0f)
        var last = -1
        for (slot in 0 until h.count) {
            town[slot] = -1
            if (h.health[slot] <= 0f) continue
            // Neighbours in the arrays often live together
            if (last < 0 || s.settlements[last].id != h.settlement[slot]) last = positionOf(s, h.settlement[slot])
            town[slot] = last
            if (last >= 0) portions[last] += portion(s.tick - h.bornTick[slot])
            townStart[(if (last < 0) towns else last) + 1]++
        }
        for (i in 0..towns) townStart[i + 1] += townStart[i]
        townStart.copyInto(fill, 0, 0, towns + 1)
        for (slot in 0 until h.count) {
            if (h.health[slot] > 0f) members[fill[if (town[slot] < 0) towns else town[slot]]++] = slot
        }
    }

    private fun byBlock(s: SimState, h: Humans, across: Int) {
        val blocks = across * across
        val living = townStart[s.settlements.size + 1]
        blockStart.fill(0)
        for (slot in 0 until h.count) {
            if (!isHere(s, slot)) continue
            block[slot] = blockAt(h.tile[slot], s.world.side, across)
            blockStart[block[slot] + 1]++
        }
        for (i in 0 until blocks) blockStart[i + 1] += blockStart[i]
        blockStart.copyInto(fill, 0, 0, blocks)
        // Taken in the order of the settlements, so each block has them in that order too
        for (i in 0 until living) {
            val slot = members[i]
            if (isHere(s, slot)) standing[fill[block[slot]]++] = slot
        }
        for (b in 0 until blocks) {
            val end = blockStart[b + 1]
            for (i in end - 1 downTo blockStart[b]) {
                runEnd[i] = if (i + 1 < end && town[standing[i]] == town[standing[i + 1]]) runEnd[i + 1] else i + 1
            }
        }
    }

    private fun positionOf(s: SimState, id: Int): Int {
        if (id < 0) return -1
        var low = 0
        var high = s.settlements.size - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = s.settlements[middle].id
            if (found == id) return middle
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    private fun portion(ageDays: Int): Float {
        val years = ageDays / Limits.DAYS_PER_YEAR
        return if (years >= DiscoveryRates.CHILD_EATS_UNTIL) 1f else DiscoveryRates.CHILD_FOOD + DiscoveryRates.CHILD_FOOD_PER_YEAR * years
    }

    private fun makeRoom(people: Int, towns: Int, blocks: Int) {
        if (town.size < people) {
            val room = minOf(Limits.MAX_HUMANS, people + people / 2 + ROOM)
            town = IntArray(room)
            block = IntArray(room)
            members = IntArray(room)
            standing = IntArray(room)
            runEnd = IntArray(room)
        }
        if (portions.size < towns) {
            portions = FloatArray(towns + ROOM)
            townStart = IntArray(towns + ROOM + 2)
        }
        if (townStart.isEmpty()) townStart = IntArray(2)
        if (blockStart.size != blocks + 1) blockStart = IntArray(blocks + 1)
        val most = maxOf(townStart.size, blocks + 1)
        if (fill.size < most) fill = IntArray(most)
    }

    private companion object {
        const val ROOM = 32
    }
}
