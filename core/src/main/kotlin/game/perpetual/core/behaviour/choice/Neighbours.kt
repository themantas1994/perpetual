package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** Who was near whom in the morning: company, and pupils for those who can teach (spec 4.5, 5.7). */
internal class Neighbours {
    private var blocks = Blocks(0)

    /** By block: the slot of the first person there. By slot: the next in the same block, always a higher one. -1 ends both. */
    private var first = IntArray(0)
    private var next = IntArray(0)

    fun read(s: SimState, blocks: Blocks) {
        this.blocks = blocks
        if (first.size != blocks.count) first = IntArray(blocks.count)
        if (next.size < s.humans.count) next = IntArray(2 * s.humans.count)
        first.fill(-1)
        for (slot in s.humans.count - 1 downTo 0) {
            next[slot] = -1
            if (!isHere(s, slot)) continue
            val block = blocks.of(s.humans.tile[slot])
            next[slot] = first[block]
            first[block] = slot
        }
    }

    /** Whether someone else is in the same block. */
    fun hasCompany(tile: TileIndex, slot: Int): Boolean {
        val someone = first[blocks.of(tile)]
        return someone >= 0 && (someone != slot || next[slot] >= 0)
    }

    /** How many people near this one could learn something from them now, up to [BehaviourRates.MOST_PUPILS]. */
    fun pupilsOf(s: SimState, slot: Int, day: Day, ctx: SimContext): Int {
        val h = s.humans
        val facts = factsOf(s.tree)
        // Without signs or speech nobody can be taught
        if (!anyKnown(h.known, slot * KNOWN_WORDS, facts.purposeNodes, Purpose.TEACH.ordinal * KNOWN_WORDS)) return 0
        val here = h.tile[slot]
        val own = blocks.of(here)
        var tags = 0
        var tagsKnown = false
        var pupils = 0
        var looks = BehaviourRates.PUPILS_LOOKED_AT
        blocks.forNear(here, BehaviourRates.PUPIL_RANGE) { block ->
            // In their own block people begin with whoever comes after them, so that a crowd does not all look at the same few
            var other = if (block == own) next[slot] else first[block]
            var wrapped = block != own
            while (looks > 0 && pupils < BehaviourRates.MOST_PUPILS) {
                if (other < 0) {
                    if (wrapped) break
                    wrapped = true
                    other = first[block]
                }
                if (other == slot || other < 0) break
                if (distance(blocks.side, here, h.tile[other]) <= BehaviourRates.PUPIL_RANGE && h.health[other] > 0) {
                    looks--
                    if (!tagsKnown) tags = day.tagsAtHome(s, slot, ctx) or ctx.resources.mask(here, reachOf(s, slot))
                    tagsKnown = true
                    if (couldLearn(s, facts, slot, other, tags)) pupils++
                }
                other = next[other]
            }
        }
        return pupils
    }

    private fun couldLearn(s: SimState, facts: TreeFacts, teacher: Int, pupil: Int, tags: Int): Boolean {
        val known = s.humans.known
        val at = pupil * KNOWN_WORDS
        val speech = knows(s.humans, teacher, facts.talk) && knows(s.humans, pupil, facts.talk)
        val years = ageDays(s, pupil) / Limits.DAYS_PER_YEAR
        for (w in 0 until KNOWN_WORDS) {
            var news = known[teacher * KNOWN_WORDS + w] and known[at + w].inv()
            while (news != 0L) {
                val node = s.tree.nodes[w * 64 + news.countTrailingZeroBits()]
                news = news and (news - 1)
                val canFollow = (node.visible || speech) && years >= node.minAge && facts.isReadyFor(known, at, node.index)
                if (canFollow && meets(node.needs, tags)) return true
            }
        }
        return false
    }
}
