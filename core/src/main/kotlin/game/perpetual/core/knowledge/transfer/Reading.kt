package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/**
 * Learning from records (spec 5.7, 5.10). The records of a day are gathered into groups of one tile, language and kind, so that a
 * library of thousands is looked through once and not once for every reader. Made anew each day, in arrays that are used again.
 *
 * A drawing is a record on stone of a node that can be seen: `draw` needs no reading, and it is the only work that makes one.
 */
internal class Reading {
    private var tile = IntArray(0)
    private var language = IntArray(0)
    private var kind = IntArray(0)

    /** `group * 6`: the nodes recorded. */
    private var bits = LongArray(0)

    /** The groups of each block, as a list. */
    private var next = IntArray(0)
    private var head = IntArray(0)
    private var table = IntArray(0)
    private var groups = 0
    private var across = 0

    /** All that is recorded anywhere. */
    private val all = LongArray(KNOWN_LONGS)
    private val candidates = LongArray(KNOWN_LONGS)

    private val monthly = DiscoverySystem.chanceOfCheck(KnowledgeRates.READ_PER_DAY)

    fun gather(s: SimState, facts: TransferFacts) {
        groups = 0
        all.fill(0)
        if (s.records.isEmpty()) return
        makeRoom(s)
        for (i in s.records.indices) {
            val record = s.records[i]
            val drawn = record.material == RecordMaterial.STONE && facts.visible[record.node]
            val how = when {
                drawn -> DRAWING
                record.material == RecordMaterial.DIGITAL -> DIGITAL
                else -> WRITING
            }
            val group = groupOf(s, record.tile, record.language, how)
            val word = record.node / Long.SIZE_BITS
            bits[group * KNOWN_LONGS + word] = bits[group * KNOWN_LONGS + word] or (1L shl record.node)
            all[word] = all[word] or (1L shl record.node)
        }
    }

    fun read(s: SimState, facts: TransferFacts, slot: Int, ctx: SimContext, rng: Rng, parts: DiscoveryParts, found: LongArray) {
        val h = s.humans
        val doing = h.doing[slot].toInt()
        // Read at work: any work or instinct but sleep
        if (groups == 0 || doing < 0 || doing == Instinct.SLEEP.ordinal || !lacksAny(s, slot, all, 0)) return

        val side = s.world.side
        val here = h.tile[slot]
        val x = here % side
        val y = here / side
        val range = KnowledgeRates.READING_RANGE
        val isLiterate = knowsNode(h, slot, facts.writing)
        var speaks: IntArray? = null
        var reach = -1
        var isPowered = false
        candidates.fill(0)
        for (by in maxOf(0, y - range) / Limits.BLOCK..minOf(side - 1, y + range) / Limits.BLOCK) {
            for (bx in maxOf(0, x - range) / Limits.BLOCK..minOf(side - 1, x + range) / Limits.BLOCK) {
                var group = head[by * across + bx]
                while (group >= 0) {
                    val at = group
                    group = next[at]
                    if (tilesApart(side, here, tile[at]) > range || !lacksAny(s, slot, bits, at * KNOWN_LONGS)) continue
                    if (kind[at] != DRAWING) {
                        if (!isLiterate) continue
                        if (kind[at] == DIGITAL) {
                            if (reach < 0) {
                                reach = parts.reachOf(s, slot)
                                isPowered = tagsInReach(s, slot, reach, ctx) and POWER != 0
                            }
                            if (!isPowered) continue
                        }
                        val tongues = speaks ?: languagesOf(s, slot).also { speaks = it }
                        if (!understands(s, tongues, language[at])) continue
                    }
                    for (word in 0 until KNOWN_LONGS) candidates[word] = candidates[word] or bits[at * KNOWN_LONGS + word]
                }
            }
        }
        for (word in 0 until KNOWN_LONGS) {
            var unknown = candidates[word] and h.known[slot * KNOWN_LONGS + word].inv()
            while (unknown != 0L) {
                val node = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(unknown)
                unknown = unknown and (unknown - 1)
                tryCopy(s, facts, slot, node, monthly, ctx, rng, parts, found)
            }
        }
    }

    private fun understands(s: SimState, speaks: IntArray, written: Int): Boolean {
        for (i in speaks.indices) if (between(s, speaks[i], written) >= KnowledgeRates.READING_UNDERSTANDING) return true
        return false
    }

    private fun lacksAny(s: SimState, slot: Int, nodes: LongArray, from: Int): Boolean {
        for (word in 0 until KNOWN_LONGS) if (nodes[from + word] and s.humans.known[slot * KNOWN_LONGS + word].inv() != 0L) return true
        return false
    }

    /** The group of these, made if it is new. */
    private fun groupOf(s: SimState, at: Int, tongue: Int, how: Int): Int {
        val mask = table.size - 1
        var place = ((at * SPREAD + tongue) * SPREAD + how) * SPREAD ushr Int.SIZE_BITS / 2 and mask
        while (true) {
            val group = table[place]
            if (group < 0) break
            if (tile[group] == at && language[group] == tongue && kind[group] == how) return group
            place = (place + 1) and mask
        }
        val group = groups++
        table[place] = group
        tile[group] = at
        language[group] = tongue
        kind[group] = how
        bits.fill(0, group * KNOWN_LONGS, (group + 1) * KNOWN_LONGS)
        val block = at / s.world.side / Limits.BLOCK * across + at % s.world.side / Limits.BLOCK
        next[group] = head[block]
        head[block] = group
        return group
    }

    private fun makeRoom(s: SimState) {
        across = (s.world.side + Limits.BLOCK - 1) / Limits.BLOCK
        if (head.size != across * across) head = IntArray(across * across)
        head.fill(-1)
        val many = s.records.size
        if (tile.size < many) {
            val room = many + many / 2 + ROOM
            tile = IntArray(room)
            language = IntArray(room)
            kind = IntArray(room)
            next = IntArray(room)
            bits = LongArray(room * KNOWN_LONGS)
            table = IntArray(Integer.highestOneBit(room * 2) * 2)
        }
        table.fill(-1)
    }

    private companion object {
        const val DRAWING = 0
        const val WRITING = 1
        const val DIGITAL = 2
        const val ROOM = 16
        const val SPREAD = -0x61c88647
        val POWER = 1 shl ResourceTag.POWER.ordinal
    }
}
