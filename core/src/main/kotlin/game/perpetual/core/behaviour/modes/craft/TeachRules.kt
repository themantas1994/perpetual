package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream

/**
 * Lessons among people who are near each other. Each learns from one teacher a day at most, which also keeps the cost of a day's
 * teaching in step with the number of people and not with its square.
 */
internal abstract class LessonRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean {
        day.today(s)
        day.forPupilsNear(s, slot, CraftRates.LOOKED_AT) { other ->
            if (isNear(s, slot, other)) return true
            true
        }
        return false
    }

    protected fun isNear(s: SimState, slot: Int, other: Int): Boolean =
        tilesBetween(s.world.side, s.humans.tile[slot], s.humans.tile[other]) <= CraftRates.PUPIL_RANGE && s.humans.health[other] > 0f
}

/** TALK: one pupil, the children first and then the closest friend. Those who listen have company. */
internal class TalkRule(parts: CraftParts, day: CraftDay) : LessonRule(parts, day) {
    /** The likeliest pupils of the teacher at work, the best first. */
    private val pupils = IntArray(CraftRates.TRIED)
    private val ranks = FloatArray(CraftRates.TRIED)

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        day.today(s)
        val h = s.humans
        val mind = day.mind(s, slot)
        var listeners = 0
        day.forPeopleNear(s, slot, CraftRates.LOOKED_AT) { other ->
            if (isNear(s, slot, other)) {
                listeners++
                val social = other * Need.entries.size + Need.SOCIAL.ordinal
                h.needs[social] = maxOf(0f, h.needs[social] - CraftRates.TALK_COMPANY)
            }
            listeners < CraftRates.LISTENERS
        }
        var count = 0
        day.forPupilsNear(s, slot, CraftRates.LOOKED_AT) { other ->
            if (isNear(s, slot, other)) {
                var rank = 0f
                val bonds = mind?.bonds
                if (bonds != null) for (i in bonds.indices) if (bonds[i].other == h.id[other]) rank = bonds[i].strength
                if (s.tick - h.bornTick[other] < CraftRates.ADULT_YEARS * Limits.DAYS_PER_YEAR) rank += CHILDREN_FIRST
                var at = minOf(count, pupils.size - 1)
                if (count < pupils.size || rank > ranks[at]) {
                    while (at > 0 && rank > ranks[at - 1]) {
                        pupils[at] = pupils[at - 1]
                        ranks[at] = ranks[at - 1]
                        at--
                    }
                    pupils[at] = other
                    ranks[at] = rank
                    count = minOf(count + 1, pupils.size)
                }
            }
            true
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
        day.forPupilsNear(s, slot, LOOKS_PER_PLACE * left) { other ->
            if (isNear(s, slot, other)) {
                val node = parts.nextLesson(s, slot, other, ctx)
                if (node >= 0) {
                    parts.teach(s, slot, other, node, ctx)
                    day.setLesson(other)
                    left--
                }
            }
            left > 0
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
