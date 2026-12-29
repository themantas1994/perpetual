package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.poisonAt

/**
 * Makes one person's plan: a purpose, an action and a target (spec 4.5). A plan without an action is the instinct of its purpose
 * ([instinctOf]).
 *
 * A purpose for which there is nothing to do is passed over for the next one: otherwise a sick neighbour whom nobody can heal, or a
 * lack of power, would keep the whole settlement idle.
 */
internal class Chooser(
    private val rules: Array<ModeRule?>,
    private val parts: OtherParts,
    private val walker: Walker,
    private val forage: Forage,
) {
    private val utility = FloatArray(Purpose.entries.size)
    private var candidates = IntArray(0)
    private var effects = FloatArray(0)

    /** The noise and the gain of a trade in the utility of teaching, for when it is worked out in full. */
    private var teachingNoise = 0f
    private var teachingGain = 1f

    fun plan(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val kept = h.target[slot]
        clear(s, slot)
        val danger = isInDanger(day, s, slot)
        val pressed = danger || needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST || stopsToEat(s, slot, day)
        if (!pressed && (goHome(s, slot, day, ctx, rng) || sleepOut(s, slot, day))) return

        weigh(s, slot, day, ctx, rng)
        var guessed = true
        while (true) {
            var best = -1
            for (p in utility.indices) if (utility[p] > 0f && (best < 0 || utility[p] > utility[best])) best = p
            if (best < 0) break
            if (best == TEACH && guessed) {
                // Now that it matters, look who is there to be taught
                guessed = false
                utility[TEACH] = teaching(s, slot, day, ctx)
                continue
            }
            utility[best] = 0f
            val purpose = Purpose.entries[best]
            if (chooseAction(s, slot, purpose, danger, kept, day, ctx, rng) ||
                chooseInstinct(s, slot, purpose, danger, kept, day, ctx, rng)
            ) {
                return
            }
        }
        rest(s, slot)
    }

    /** A child who can speak or make signs may teach, though it does no work yet (spec 4.7, 7.3). */
    fun planInfant(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng): Boolean {
        clear(s, slot)
        return day.pupilsOf(s, slot, ctx) > 0 && chooseAction(s, slot, Purpose.TEACH, false, -1, day, ctx, rng)
    }

    private fun clear(s: SimState, slot: Int) {
        s.humans.purpose[slot] = -1
        s.humans.action[slot] = -1
        s.humans.target[slot] = -1
        s.humans.workLeft[slot] = 0f
    }

    private fun set(s: SimState, slot: Int, purpose: Purpose, action: Int, target: TileIndex): Boolean {
        s.humans.purpose[slot] = purpose.ordinal.toByte()
        s.humans.action[slot] = action.toShort()
        s.humans.target[slot] = target
        s.humans.workLeft[slot] = BehaviourRates.PLAN_EVERY.toFloat()
        return true
    }

    /**
     * `need x worth + noise`, more for the trade they are best at. A purpose without a need stays at 0. To look for pupils takes the
     * most time of all, so for teaching this is what it would be with as many as count.
     */
    private fun weigh(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng) {
        // Whoever is parched or freezing sees to that first: an empty store worries them only once they are well
        val urgent = needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST || needOf(s, slot, Need.COLD) >= BehaviourRates.PRESSING
        for (i in utility.indices) {
            val need = when {
                i == TEACH -> mostTeachingNeed(s, slot)
                urgent && i == Purpose.FOOD.ordinal -> needOf(s, slot, Need.HUNGER)
                else -> needOf(day, s, slot, Purpose.entries[i], ctx)
            }
            // Everyone draws the same number of times, whatever they need
            val noise = rng.float() * BehaviourRates.NOISE
            if (i == TEACH) teachingNoise = noise
            utility[i] = if (need <= 0f) 0f else need * WORTH[i] + noise
        }
        teachingGain = 1f
        val best = bestSkill(s, slot)
        if (best >= 0) {
            val skill = s.humans.skill[slot * s.tree.nodes.size + best]
            val trade = factsOf(s.tree).nodePurpose[best].toInt()
            val gain = 1 + skill / BehaviourRates.TRADE_GAIN
            utility[trade] *= gain
            if (trade == TEACH) teachingGain = gain
        }
        if (oldHome(s, slot) >= 0) utility[Purpose.TRAVEL.ordinal] += BehaviourRates.DREAM_GAIN
    }

    /** The need to teach with as many pupils as count, 0 for those who have no way of teaching. */
    private fun mostTeachingNeed(s: SimState, slot: Int): Float {
        val facts = factsOf(s.tree)
        if (!anyKnown(s.humans.known, slot * KNOWN_WORDS, facts.purposeNodes, TEACH * KNOWN_WORDS)) return 0f
        return minOf(FULL, BehaviourRates.TEACH_NEED * traitOf(s, slot, Trait.SOCIABILITY) * BehaviourRates.MOST_PUPILS)
    }

    /** What teaching comes to with the pupils that are there. */
    private fun teaching(s: SimState, slot: Int, day: Day, ctx: SimContext): Float {
        val need = needOf(day, s, slot, Purpose.TEACH, ctx)
        return if (need <= 0f) 0f else (need * WORTH[TEACH] + teachingNoise) * teachingGain
    }

    /** The node that they are most skilled in and that gives an action, -1 for none with any skill. */
    private fun bestSkill(s: SimState, slot: Int): Int {
        val facts = factsOf(s.tree)
        val first = slot * s.tree.nodes.size
        var best = -1
        var most = 0
        for (w in 0 until KNOWN_WORDS) {
            var left = s.humans.known[slot * KNOWN_WORDS + w]
            while (left != 0L) {
                val node = w * 64 + left.countTrailingZeroBits()
                left = left and (left - 1)
                val skill = s.humans.skill[first + node].toInt()
                if (skill > most && facts.nodePurpose[node] >= 0) {
                    most = skill
                    best = node
                }
            }
        }
        return best
    }

    // ---- An action

    /** Of the actions for this purpose that can be done now, the one with the highest effect. */
    private fun chooseAction(
        s: SimState,
        slot: Int,
        purpose: Purpose,
        danger: Boolean,
        kept: TileIndex,
        day: Day,
        ctx: SimContext,
        rng: Rng,
    ): Boolean {
        val facts = factsOf(s.tree)
        if (!anyKnown(s.humans.known, slot * KNOWN_WORDS, facts.purposeNodes, purpose.ordinal * KNOWN_WORDS)) return false
        val count = collect(s, slot, purpose, danger, day, facts)
        if (count == 0) return false

        // Equal effects are common among beginners. Each begins to look somewhere else, so they do not all take the same one
        val start = rng.int(count)
        while (true) {
            var best = -1
            var most = 0f
            for (c in start until count) {
                if (effects[c] > most) {
                    most = effects[c]
                    best = c
                }
            }
            for (c in 0 until start) {
                if (effects[c] > most) {
                    most = effects[c]
                    best = c
                }
            }
            if (best < 0) return false
            effects[best] = 0f
            val a = s.tree.actions[candidates[best]]
            if (!canStart(s, slot, a, day, ctx)) continue
            val target = targetOf(s, slot, a, day, ctx, rng)
            if (target >= 0 && isGoodTarget(s, slot, target, kept, day, ctx)) return set(s, slot, purpose, a.index, target)
        }
    }

    /** Fills [candidates] with the actions for this purpose that they know and are old enough for, and returns how many there are. */
    private fun collect(s: SimState, slot: Int, purpose: Purpose, danger: Boolean, day: Day, facts: TreeFacts): Int {
        if (candidates.size < s.tree.actions.size) {
            candidates = IntArray(s.tree.actions.size)
            effects = FloatArray(s.tree.actions.size)
        }
        val days = ageDays(s, slot)
        val tools = day.toolFactor(slot)
        val machines = day.machineFactor(slot)
        var count = 0
        for (w in 0 until KNOWN_WORDS) {
            var left = s.humans.known[slot * KNOWN_WORDS + w] and facts.purposeNodes[purpose.ordinal * KNOWN_WORDS + w]
            while (left != 0L) {
                val node = s.tree.nodes[w * 64 + left.countTrailingZeroBits()]
                left = left and (left - 1)
                if (days < node.minAge * Limits.DAYS_PER_YEAR) continue
                for (i in node.gives) {
                    val a = s.tree.actions[i]
                    if (a.serves != purpose || rules[a.mode.ordinal] == null) continue
                    // With danger beside them people turn to arms or run. Law and forecasts can wait
                    if (danger && purpose == Purpose.SAFETY && a.mode != Mode.ARM) continue
                    candidates[count] = i
                    effects[count++] = effectWith(s, facts, slot, a, tools, if (isMachineWork(a.mode)) machines else 1f)
                }
            }
        }
        return count
    }

    /** Whether an action can be done now, today's work in the settlement included. */
    fun canStart(s: SimState, slot: Int, a: ActionDef, day: Day, ctx: SimContext): Boolean {
        val rule = rules[a.mode.ordinal] ?: return false
        return isAble(s, slot, a) && day.hasInReach(s.tree.nodes[a.givenBy].needs, s, slot, ctx) && rule.canStart(s, slot, a, ctx)
    }

    fun effectOf(s: SimState, slot: Int, a: ActionDef, day: Day): Float =
        effectWith(s, factsOf(s.tree), slot, a, day.toolFactor(slot), if (isMachineWork(a.mode)) day.machineFactor(slot) else 1f)

    /** Where the rule sends them. Boats and carts take people wherever they wish to go. */
    private fun targetOf(s: SimState, slot: Int, a: ActionDef, day: Day, ctx: SimContext, rng: Rng): TileIndex {
        val target = checkNotNull(rules[a.mode.ordinal]).target(s, slot, a, ctx)
        val travels = a.serves == Purpose.TRAVEL && (a.mode == Mode.CROSS_WATER || a.mode == Mode.MOVE_FAST)
        return if (target < 0 && travels) destination(s, slot, day, ctx, rng) else target
    }

    private fun isGoodTarget(
        s: SimState,
        slot: Int,
        target: TileIndex,
        kept: TileIndex,
        day: Day,
        ctx: SimContext,
        within: Int = 0,
    ): Boolean {
        val g = day.groupOf[slot]
        if (day.tied[slot] && g >= 0 && distance(s.world.side, target, day.town(g).home) > BehaviourRates.HOME_RANGE + within) return false
        // Memories are costly to look through. Whoever goes on where they were has no new reason to
        if (target != kept && target != s.humans.tile[slot] && isBadPlace(s, slot, target)) return false
        return walker.canReach(s, slot, target, ctx, within)
    }

    private fun isBadPlace(s: SimState, slot: Int, tile: TileIndex): Boolean =
        parts.feelingAt(s, s.humans.id[slot], tile) < BehaviourRates.BAD_PLACE

    // ---- An instinct

    private fun chooseInstinct(
        s: SimState,
        slot: Int,
        purpose: Purpose,
        danger: Boolean,
        kept: TileIndex,
        day: Day,
        ctx: SimContext,
        rng: Rng,
    ): Boolean {
        val here = s.humans.tile[slot]
        val target = when (purpose) {
            Purpose.FOOD -> forage.find(s, day, slot, kept).let { if (it >= 0) it else distantFood(s, slot, day, ctx) }

            // Whoever has had water today, or stands beside all there is, has no reason to go for it
            Purpose.WATER -> {
                val water = if (hasWater(day, s, slot, ctx) || needOf(s, slot, Need.THIRST) <= 0f) -1 else waterside(s, here, ctx)
                if (water >= 0 && walker.isThere(s, slot, water)) -1 else water
            }

            Purpose.WARMTH -> if (needOf(s, slot, Need.COLD) > 0f) naturalShelter(s, slot, day, ctx) else -1

            Purpose.SHELTER -> if (isHome(s, s.humans.home[slot])) -1 else naturalShelter(s, slot, day, ctx)

            Purpose.HEALTH -> {
                val own = FULL - s.humans.health[slot]
                if (own > 0f && own >= day.careOf(s, slot)) return rest(s, slot)
                -1
            }

            Purpose.SAFETY -> if (danger) here else -1

            Purpose.TRAVEL -> destination(s, slot, day, ctx, rng)

            Purpose.MAKE, Purpose.STUDY -> if (day.hasCompany(here, slot)) here else -1

            Purpose.TEACH -> here

            Purpose.RECORD, Purpose.POWER -> -1
        }
        if (target < 0) return false
        val within = if (purpose == Purpose.FOOD) BehaviourRates.FORAGE_RANGE else 0
        if (purpose != Purpose.SAFETY && !isGoodTarget(s, slot, target, target, day, ctx, within)) return false
        return set(s, slot, purpose, -1, target)
    }

    /** Food further off, for those who are truly hungry or belong nowhere. -1 if the last look at the map found none. */
    private fun distantFood(s: SimState, slot: Int, day: Day, ctx: SimContext): TileIndex {
        if (day.groupOf[slot] >= 0 && needOf(s, slot, Need.HUNGER) < BehaviourRates.PRESSING) return -1
        return nearestSupply(s, ctx, ResourceTag.EDIBLE, s.humans.tile[slot], BehaviourRates.FOOD_SEARCH)
    }

    /** The nearest fresh water, or if there is none the nearest water of any kind. */
    private fun waterside(s: SimState, from: TileIndex, ctx: SimContext): TileIndex {
        val fresh = nearestSupply(s, ctx, ResourceTag.FRESH_WATER, from, BehaviourRates.WATER_SEARCH)
        return if (fresh >= 0) fresh else nearestSupply(s, ctx, ResourceTag.WATER, from, BehaviourRates.WATER_SEARCH)
    }

    /** By their own people, or among trees or rocks close by, or else where they are. */
    private fun naturalShelter(s: SimState, slot: Int, day: Day, ctx: SimContext): TileIndex {
        val g = day.groupOf[slot]
        if (g >= 0) return day.town(g).home
        val here = s.humans.tile[slot]
        val trees = nearestSupply(s, ctx, ResourceTag.WOOD, here, BehaviourRates.SHELTER_SEARCH)
        if (trees >= 0) return trees
        val rocks = nearestSupply(s, ctx, ResourceTag.STONE, here, BehaviourRates.SHELTER_SEARCH)
        return if (rocks >= 0) rocks else here
    }

    /** Rest, or calling out for the company that is not there. Always possible. */
    private fun rest(s: SimState, slot: Int): Boolean {
        val home = s.humans.home[slot]
        val here = s.humans.tile[slot]
        val near = isHome(s, home) && distance(s.world.side, here, home) <= BehaviourRates.HOME_RANGE
        return set(s, slot, Purpose.HEALTH, -1, if (near) home else here)
    }

    // ---- Home and travel

    /**
     * Someone further from home than they can fetch from, or worn out and not at home, goes back (spec 4.5 gives no purpose for it).
     * If there is no way, they stay where they are, and one day belong there no more: the lonely sooner.
     */
    private fun goHome(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng): Boolean {
        val g = day.groupOf[slot]
        if (g < 0) return false
        val home = day.town(g).home
        val away = distance(s.world.side, s.humans.tile[slot], home)
        val tired = needOf(s, slot, Need.FATIGUE) >= BehaviourRates.PRESSING
        if (away <= if (tired) BehaviourRates.HOME_RANGE else reachOf(s, slot)) return false
        if (walker.getsHome(s, slot, home, ctx)) return set(s, slot, Purpose.TRAVEL, -1, home)
        val lonely = needOf(s, slot, Need.SOCIAL) >= BehaviourRates.LONELY
        if (rng.chance(if (lonely) BehaviourRates.CUT_OFF_LEAVES * BehaviourRates.LONELY_LEAVES else BehaviourRates.CUT_OFF_LEAVES)) {
            s.humans.settlement[slot] = -1
        }
        return tired && rest(s, slot)
    }

    /** Hunger keeps people from going home only if it is great, there is much to eat where they are, and nothing at home. */
    private fun stopsToEat(s: SimState, slot: Int, day: Day): Boolean {
        val g = day.groupOf[slot]
        return needOf(s, slot, Need.HUNGER) >= BehaviourRates.STOP_TO_EAT &&
            (g < 0 || day.town(g).stock[Good.FOOD.ordinal] < day.appetite[g]) &&
            forage.isGoodAround(s, slot, outputOf(s, slot, day, physical = true))
    }

    /** Someone worn out who belongs nowhere sleeps where they are. */
    private fun sleepOut(s: SimState, slot: Int, day: Day): Boolean =
        day.groupOf[slot] < 0 && needOf(s, slot, Need.FATIGUE) >= BehaviourRates.PRESSING && rest(s, slot)

    /** Where to travel: the old home of a dream, a place of good memories, or somewhere new. -1 if they find nothing. */
    private fun destination(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng): TileIndex {
        val dream = oldHome(s, slot)
        if (dream >= 0) return dream
        val here = s.humans.tile[slot]
        val range = travelRange(s, slot, ctx)
        val memories = s.minds[s.humans.id[slot]]?.memories
        if (memories != null && memories.isNotEmpty()) {
            val tile = memories[rng.int(memories.size)].tile
            val fits = tile >= 0 && tile != here && distance(s.world.side, here, tile) <= range
            if (fits && parts.feelingAt(s, s.humans.id[slot], tile) > BehaviourRates.GOOD_PLACE) return tile
        }
        val starving = day.groupOf[slot].let { it >= 0 && day.hungerOf(it) > BehaviourRates.STARVING }
        val side = s.world.side
        var spare = -1
        repeat(BehaviourRates.JOURNEY_TRIES) {
            val x = here % side + rng.int(2 * range + 1) - range
            val y = here / side + rng.int(2 * range + 1) - range
            val tile = y * side + x
            if (x !in 0 until side || y !in 0 until side || tile == here || s.world.water[tile].toInt() != 0) return@repeat
            if (poisonAt(s, tile) > s.humans.tolerance[slot * NEEDS + POISON] || isBadPlace(s, slot, tile)) return@repeat
            // Whoever leaves a starving home looks for food
            if (!starving || ctx.resources.distance(ResourceTag.EDIBLE, tile) <= BehaviourRates.FORAGE_RANGE) return tile
            spare = tile
        }
        return spare
    }

    private fun travelRange(s: SimState, slot: Int, ctx: SimContext): Int {
        val endurance = BehaviourRates.TRAIT_BASE + BehaviourRates.TRAIT_GAIN * traitOf(s, slot, Trait.ENDURANCE)
        val map = if (walker.hasMap(s, slot)) BehaviourRates.MAP_RANGE_GAIN else 1f
        val tiles = BehaviourRates.JOURNEY_DAYS * walker.dailyTiles(s, slot, ctx) * endurance * map
        return tiles.toInt().coerceIn(1, s.world.side)
    }

    /** The old home a Perpetual dreams of, if it is within 40 tiles and they are not there (spec 7.4), else -1. */
    private fun oldHome(s: SimState, slot: Int): TileIndex {
        val h = s.humans
        if (h.soul[slot] < 0 || ageDays(s, slot) < BehaviourRates.DREAM_AGE * Limits.DAYS_PER_YEAR) return -1
        val home = parts.dreamHome(s, h.id[slot])
        val away = if (home < 0) 0 else distance(s.world.side, h.tile[slot], home)
        return if (away in 1..BehaviourRates.DREAM_RANGE) home else -1
    }

    private companion object {
        const val FULL = 100f
        const val POISON = 3 // Tol.POISON_MAX
        val TEACH = Purpose.TEACH.ordinal

        /** What a point of each need is worth, in the order of [Purpose] (spec 4.5). */
        val WORTH = floatArrayOf(1.2f, 1.3f, 1.2f, 0.6f, 0.9f, 1f, 0.5f, 0.5f, 0.4f, 0.6f, 0.5f, 0.5f)
    }
}
