package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait

/**
 * Raises the signs that no other system raises (spec 5.3). Then a thirtieth of the people take stock: they count what they have lived
 * through (5.4), collect the signs around them, and may find something out (5.6).
 *
 * Someone who is away from the world, or whose health is 0, is passed over until their next turn.
 */
class DiscoverySystem internal constructor(private val parts: DiscoveryParts) : SimSystem {
    constructor() : this(BuiltDiscoveryParts)

    override val name: String = "discovery"

    // Scratch space: nothing in here is needed on the next day
    private val company = Company()
    private val signs = DaySigns()
    private val landSigns = LandSigns(signs)
    private val peopleSigns = PeopleSigns(signs, company, parts)
    private val needs = FloatArray(Purpose.entries.size)
    private var rules: NodeRules? = null

    override fun update(state: SimState, ctx: SimContext) {
        val rules = rules?.takeIf { it.tree === state.tree } ?: NodeRules(state.tree).also { rules = it }
        val rng = ctx.rng(Stream.KNOWLEDGE)
        val h = state.humans
        company.count(state)
        signs.begin(state)
        landSigns.look(state, ctx, rng)
        peopleSigns.look(state, ctx, rng)
        for (slot in 0 until h.count) h.studyDays[slot] -= h.studyDays[slot] * DiscoveryRates.STUDY_FADE

        var slot = state.tick % DiscoveryRates.CHECK_EVERY
        while (slot < h.count) {
            val days = state.tick - h.bornTick[slot]
            if (company.isHere(state, slot) && days >= DiscoveryRates.CHECKED_FROM * Limits.DAYS_PER_YEAR) {
                // Also for the land that has changed around someone who stays where they are
                lookAround(state, slot)
                live(state, slot, days)
                see(state, slot, ctx)
                discover(state, slot, rules, ctx, rng)
            }
            slot += DiscoveryRates.CHECK_EVERY
        }
    }

    /** The experiences that are counted at the check (spec 5.4). */
    private fun live(s: SimState, slot: Int, days: Int) {
        val h = s.humans
        val town = company.townOf(slot)
        val crowd = company.crowdOf(slot)
        val group = maxOf(crowd, if (town < 0) 0 else company.sizeOf(town))
        if (group > DiscoveryRates.GROUP_OTHERS) count(h, slot, Counter.GROUP_YEARS, DiscoveryRates.CHECK_EVERY)
        if (crowd >= DiscoveryRates.CROWD) count(h, slot, Counter.CROWDED_LIVING, DiscoveryRates.CHECK_EVERY)
        if (town >= 0 && s.settlements[town].stock[FOOD] >= DiscoveryRates.STORE_DAYS * company.appetiteOf(town)) {
            count(h, slot, Counter.STORES_KEPT, 1)
        }
        if (h.foodDebt[slot] > 0f && days >= DiscoveryRates.DEBTOR_AGE * Limits.DAYS_PER_YEAR) count(h, slot, Counter.DEBTS_HELD, 1)
        company.greetStrangers(s, slot)
    }

    /** Takes the signs of their block and the 8 around it for life. The first of each kind is an event of its own. */
    private fun see(s: SimState, slot: Int, ctx: SimContext) {
        val h = s.humans
        val near = ctx.signs.near(h.tile[slot])
        var fresh = near and h.phenomena[slot].inv()
        h.phenomena[slot] = h.phenomena[slot] or near
        while (fresh != 0L) {
            val phenomenon = java.lang.Long.numberOfTrailingZeros(fresh)
            fresh = fresh and fresh - 1
            ctx.events += event(s, slot, EventKind.FIRST_SIGHT, s.tree.phenomena.getOrNull(phenomenon), keep = false)
        }
    }

    private fun discover(s: SimState, slot: Int, rules: NodeRules, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val nodes = s.tree.nodes
        val curiosity = DiscoveryRates.CURIOSITY_BASE + h.traits[slot * TRAITS + Trait.CURIOSITY.ordinal]
        val study = minOf(DiscoveryRates.MOST_STUDY, h.studyDays[slot] / DiscoveryRates.STUDY_DAYS)
        val mind = curiosity * (1 + DiscoveryRates.STUDY_GAIN * study)
        needs.fill(UNASKED)
        var tags = 0
        var tagsKnown = false
        var found = -1
        var passed = 0
        val next = nextNodes(s.tree)
        val first = next.of(s, slot)
        for (word in 0 until KNOWN_LONGS) {
            var bits = next.nodes[first + word]
            while (bits != 0L) {
                val i = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
                bits = bits and (bits - 1)
                if (!rules.isExposed(h, slot, i)) continue
                val node = nodes[i]
                if (node.needs.isNotEmpty()) {
                    if (!tagsKnown) {
                        tags = tagsInReach(s, slot, parts.reachOf(s, slot), ctx)
                        tagsKnown = true
                    }
                    if (!hasEach(node.needs, tags)) continue
                }
                val daily = node.dailyChance * mind *
                    (1 + DiscoveryRates.NEED_GAIN * need(s, slot, rules.purpose[i], ctx) / FULL) *
                    (1 + rules.earlierSkill(h, slot, i) / DiscoveryRates.SKILL_GAIN)
                // Each that passes takes the place of the one before with chance 1/n, so all are equally likely in the end
                if (rng.chance(chanceOfCheck(daily)) && rng.int(++passed) == 0) found = i
            }
        }
        if (found >= 0) learnFirst(s, slot, found, ctx)
    }

    private fun need(s: SimState, slot: Int, purpose: Int, ctx: SimContext): Float {
        if (purpose < 0) return 0f
        if (needs[purpose] == UNASKED) needs[purpose] = parts.needFor(s, slot, PURPOSES[purpose], ctx)
        return needs[purpose]
    }

    /** They find it out by themselves. The first person ever to know it goes into the chronicle. */
    private fun learnFirst(s: SimState, slot: Int, node: Int, ctx: SimContext) {
        val h = s.humans
        val word = slot * KNOWN_LONGS + node / Long.SIZE_BITS
        h.known[word] = h.known[word] or (1L shl node)
        h.skill[slot * s.tree.nodes.size + node] = DiscoveryRates.FIRST_SKILL.toByte()
        h.lastUsed[slot * s.tree.nodes.size + node] = (s.tick / DiscoveryRates.CHECK_EVERY).toShort()
        val firstEver = s.firstKnown[node] < 0
        if (firstEver) s.firstKnown[node] = s.tick
        ctx.events += event(s, slot, EventKind.DISCOVERY, s.tree.nodes[node].id, keep = firstEver)
    }

    private fun event(s: SimState, slot: Int, kind: EventKind, tag: String?, keep: Boolean): SimEvent {
        val h = s.humans
        return SimEvent(s.tick, kind, actor = h.id[slot], tile = h.tile[slot], tag = tag, actorName = h.name[slot], keep = keep)
    }

    internal companion object {
        private const val TRAITS = 8
        private const val FULL = 100f
        private const val UNASKED = -1f
        private val FOOD = Good.FOOD.ordinal
        private val PURPOSES = Purpose.entries.toTypedArray()

        /** The chance of at least one success in the days between two checks: `1 - (1 - min(1, daily))^30` (spec 5.6). */
        fun chanceOfCheck(daily: Float): Float {
            val not = 1.0 - minOf(1f, daily)
            var never = 1.0
            repeat(DiscoveryRates.CHECK_EVERY) { never *= not }
            return (1.0 - never).toFloat()
        }
    }
}
