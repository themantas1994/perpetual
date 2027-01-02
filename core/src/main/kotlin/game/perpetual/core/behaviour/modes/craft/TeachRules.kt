package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.humans.MemoryRates
import game.perpetual.core.knowledge.NextNodes

/**
 * Lessons among people who are near each other. Each learns from one teacher a day at most, which also keeps the cost of a day's
 * teaching in step with the number of people and not with its square.
 */
internal abstract class LessonRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean {
        day.today(s)
        day.forPupilsNear(s, slot, CraftRates.LOOKED_AT, 0) { other ->
            if (isNear(s, slot, other)) return true
            true
        }
        return false
    }

    /**
     * Calls [with] for those of the next [looks] pupils near the teacher who could learn something from them, or for all of them if
     * that is not known. The looks begin each day after the last one's. [with] must not give a lesson.
     */
    protected inline fun forLearnersNear(s: SimState, slot: Int, looks: Int, next: NextNodes?, with: (Int) -> Unit) {
        val turn = slot + s.tick.toLong() * looks
        if (next == null) {
            day.forPupilsNear(s, slot, looks, turn) { other ->
                with(other)
                true
            }
        } else {
            day.forOpenPupilsNear(s, slot, looks, turn, next) { other -> if (next.isAnyFor(s, slot, other)) with(other) }
        }
    }

    protected fun isNear(s: SimState, slot: Int, other: Int): Boolean =
        tilesBetween(s.world.side, s.humans.tile[slot], s.humans.tile[other]) <= CraftRates.PUPIL_RANGE && s.humans.health[other] > 0f
}

/** TALK: one pupil, the children first and then the closest friend. Those who listen have company. */
internal class TalkRule(parts: CraftParts, day: CraftDay) : LessonRule(parts, day) {
    /** The likeliest pupils of the teacher at work, the best first: those they have a bond with and those looked at today. */
    private val pupils = IntArray(MemoryRates.BONDS_MAX + CraftRates.LOOKED_AT)
    private val ranks = FloatArray(MemoryRates.BONDS_MAX + CraftRates.LOOKED_AT)
    private var count = 0

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        day.today(s)
        val h = s.humans
        var listeners = 0
        day.forPeopleNear(s, slot, CraftRates.LOOKED_AT) { other ->
            if (isNear(s, slot, other)) {
                listeners++
                val social = other * Need.entries.size + Need.SOCIAL.ordinal
                h.needs[social] = maxOf(0f, h.needs[social] - CraftRates.TALK_COMPANY)
            }
            listeners < CraftRates.LISTENERS
        }
        count = 0
        val next = parts.nextNodes(s)
        val bonds = day.mind(s, slot)?.bonds
        if (bonds != null) {
            for (i in bonds.indices) {
                val other = h.slotOf(bonds[i].other)
                if (other < 0 || other == slot || !day.isPupil(s, other) || !isNear(s, slot, other)) continue
                if (next == null || next.isAnyFor(s, slot, other)) add(s, other, bonds[i].strength)
            }
        }
        forLearnersNear(s, slot, CraftRates.LOOKED_AT, next) { other ->
            if (isNear(s, slot, other) && !isBonded(bonds, h.id[other])) add(s, other, 0f)
        }
        val signs = a.id == "signal"
        for (i in 0 until count) {
            val node = parts.nextLesson(s, slot, pupils[i], ctx)
            // Signs carry only what can be seen
            if (node < 0 || (signs && !s.tree.nodes[node].visible)) continue
            parts.teach(s, slot, pupils[i], node, ctx)
            day.setLesson(pupils[i])
            return
        }
    }

    private fun isBonded(bonds: List<Bond>?, id: Int): Boolean {
        if (bonds != null) for (i in bonds.indices) if (bonds[i].other == id) return true
        return false
    }

    /** Puts a pupil in their place, the first of equals staying first. */
    private fun add(s: SimState, other: Int, bond: Float) {
        val child = s.tick - s.humans.bornTick[other] < CraftRates.ADULT_YEARS * Limits.DAYS_PER_YEAR
        val rank = if (child) bond + CHILDREN_FIRST else bond
        var at = count++
        while (at > 0 && rank > ranks[at - 1]) {
            pupils[at] = pupils[at - 1]
            ranks[at] = ranks[at - 1]
            at--
        }
        pupils[at] = other
        ranks[at] = rank
    }

    private companion object {
        /** Above any bond, so that a child stands before every grown person. */
        const val CHILDREN_FIRST = 1000f
    }
}

/** CLASS: many pupils at once, and more in a school. */
internal class ClassRule(parts: CraftParts, day: CraftDay) : LessonRule(parts, day) {
    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        val town = townOf(s, slot)
        var gain = 1f
        if (town >= 0 && day.site(s, town, CraftDay.SCHOOL, SiteType.SCHOOL) >= 0) gain += CraftRates.SITE_BONUS
        var left = StrictMath.round(CraftRates.CLASS_PER_E * e * gain)
        val looks = LOOKS_PER_PLACE * left
        var count = 0
        val next = parts.nextNodes(s)
        forLearnersNear(s, slot, looks, next) { day.gathered[count++] = it }
        var i = 0
        while (left > 0 && i < count) {
            val other = day.gathered[i++]
            if (!isNear(s, slot, other)) continue
            val node = parts.nextLesson(s, slot, other, ctx)
            if (node < 0) continue
            parts.teach(s, slot, other, node, ctx)
            day.setLesson(other)
            left--
        }
        if (town >= 0 && a.id == "school") found(s, town, e)
    }

    /** The school that the first day of teaching at one builds (spec 4.9). */
    private fun found(s: SimState, town: Int, e: Float) {
        if (day.site(s, town, CraftDay.SCHOOL, SiteType.SCHOOL) >= 0) return
        val spot = nearestTile(s.world.side, s.settlements[town].home, CraftRates.TOWN_RANGE) {
            isLand(s, it) && isClear(s, it) && !hasJob(s, it)
        }
        if (spot < 0) return
        makeSite(s, spot, SiteType.SCHOOL, levelOf(e))
        day.sites[town * CraftDay.SITE_KINDS + CraftDay.SCHOOL] = spot
    }

    private companion object {
        const val LOOKS_PER_PLACE = 4
    }
}

/**
 * BROADCAST: each in the settlement who can read, or who knows a way of signalling, may learn one node that the sender knows.
 * One a day of each settlement sends each kind.
 */
internal class BroadcastRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean = !day.isDone(town, a.index)

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (day.isDone(town, a.index)) return
        day.setDone(town, a.index)
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val chance = CraftRates.BROADCAST_PER_E * e
        for (i in 0 until day.members(s, town)) {
            val other = day.member(s, town, i)
            if (other == slot || !hears(s, other) || !rng.chance(chance)) continue
            val count = news(s, slot, other, -1)
            if (count == 0) continue
            parts.learn(s, other, news(s, slot, other, rng.int(count)), ctx)
        }
    }

    private fun hears(s: SimState, slot: Int): Boolean {
        val hearing = day.facts.hearing
        for (w in 0 until KNOWN_WORDS) if (s.humans.known[slot * KNOWN_WORDS + w] and hearing[w] != 0L) return true
        return false
    }

    /** Whether the sender knows [node] and the other could learn it: they lack it and know what comes before it. */
    private fun isReady(s: SimState, to: Int, node: Int): Boolean {
        val n = s.tree.nodes[node]
        for (i in n.knowledge.indices) if (!knows(s, to, n.knowledge[i])) return false
        for (i in n.knowledgeAny.indices) {
            val choice = n.knowledgeAny[i]
            var any = false
            for (j in choice.indices) any = any || knows(s, to, choice[j])
            if (!any) return false
        }
        return true
    }

    /** The number [turn] of what [from] can teach [to], or if [turn] is -1 how much there is. */
    private fun news(s: SimState, from: Int, to: Int, turn: Int): Int {
        var count = 0
        for (w in 0 until KNOWN_WORDS) {
            var bits = s.humans.known[from * KNOWN_WORDS + w] and s.humans.known[to * KNOWN_WORDS + w].inv()
            while (bits != 0L) {
                val node = w * Long.SIZE_BITS + bits.countTrailingZeroBits()
                bits = bits and (bits - 1)
                if (!isReady(s, to, node)) continue
                if (count == turn) return node
                count++
            }
        }
        return count
    }
}
