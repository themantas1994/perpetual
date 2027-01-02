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

/**
 * Makes one person's plan: a purpose, an action and a target (spec 4.5). A plan without an action is the instinct of its purpose.
 *
 * A purpose for which there is nothing to do is passed over for the next one: otherwise a sick neighbour whom nobody can heal, or a
 * lack of power, would keep the whole settlement idle.
 */
internal class Chooser(private val rules: Array<ModeRule?>, parts: OtherParts, private val walker: Walker, private val forage: Forage) {
    private val journeys = Journeys(parts, walker)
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
        if (!danger && needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST && !hasWater(day, s, slot, ctx)) {
            if (drinksAtHome(s, slot, day, ctx) && goHome(s, slot, day, ctx, rng)) return
            // Thirst kills within three days and hunger takes weeks. To weigh them let those whose trade is food die beside a river
            if (seesToWater(s, slot, kept, day, ctx, rng)) return
        }

        weigh(s, slot, day, ctx, rng)
        var guessed = true
        while (true) {
            var best = -1
            var second = 0f
            for (p in utility.indices) {
                if (best < 0 && utility[p] > 0f) {
                    best = p
                } else if (best >= 0 && utility[p] > utility[best]) {
                    second = utility[best]
                    best = p
                } else if (utility[p] > second) {
                    second = utility[p]
                }
            }
            if (best < 0) break
            if (!isTradeKnown && utility[best] < MOST_GAIN * second) {
                favourTrade(s, slot)
                continue
            }
            if (best == TEACH && guessed) {
                // Now that it matters, look who is there to be taught
                guessed = false
                if (!isTradeKnown) favourTrade(s, slot)
                utility[TEACH] = teaching(s, slot, day, ctx)
                continue
            }
            utility[best] = 0f
            val purpose = PURPOSES[best]
            val chosen = if (purpose == Purpose.FOOD) {
                chooseFood(s, slot, danger, kept, day, ctx, rng)
            } else {
                chooseAction(s, slot, purpose, danger, kept, day, ctx, rng) || chooseInstinct(s, slot, purpose, danger, kept, day, ctx, rng)
            }
            if (chosen) return
        }
        // What presses them cannot be had here. At home there may be more, and to lie down would be the end of them
        if (!pressed || danger || !goHome(s, slot, day, ctx, rng)) rest(s, slot)
    }

    private fun seesToWater(s: SimState, slot: Int, kept: TileIndex, day: Day, ctx: SimContext, rng: Rng): Boolean =
        chooseAction(s, slot, Purpose.WATER, false, kept, day, ctx, rng) ||
            chooseInstinct(s, slot, Purpose.WATER, false, kept, day, ctx, rng) ||
            goHome(s, slot, day, ctx, rng)

    /** A child who can speak or make signs may teach, though it does no work yet (spec 4.7, 7.3). */
    fun planInfant(s: SimState, slot: Int, day: Day, ctx: SimContext, rng: Rng): Boolean {
        clear(s, slot)
        return day.neighbours.pupilsOf(s, slot, day, ctx) > 0 && chooseAction(s, slot, Purpose.TEACH, false, -1, day, ctx, rng)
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
                i == Purpose.SHELTER.ordinal && isSheltered(s, slot, day) -> BehaviourRates.SHELTERED_NEED
                else -> needOf(day, s, slot, PURPOSES[i], ctx)
            }
            // Everyone draws the same number of times, whatever they need
            val noise = rng.float() * BehaviourRates.NOISE
            if (i == TEACH) teachingNoise = noise
            utility[i] = if (need <= 0f) 0f else need * WORTH[i] + noise
        }
        teachingGain = 1f
        isTradeKnown = false
        if (journeys.oldHome(s, slot) >= 0) {
            favourTrade(s, slot)
            utility[Purpose.TRAVEL.ordinal] += BehaviourRates.DREAM_GAIN
        }
    }

    /** Whether they are among their own people already and know no better shelter: then there is time for other things. */
    private fun isSheltered(s: SimState, slot: Int, day: Day): Boolean {
        val g = day.groupOf[slot]
        return g >= 0 && s.humans.tile[slot] == day.town(g).home && !isHome(s, s.humans.home[slot]) &&
            !anyKnown(s.humans.known, slot * KNOWN_WORDS, factsOf(s.tree).purposeNodes, Purpose.SHELTER.ordinal * KNOWN_WORDS)
    }

    /** Whether [utility] has the gain of the trade yet. That is at most half as much again, so it matters only between close ones. */
    private var isTradeKnown = false

    private fun favourTrade(s: SimState, slot: Int) {
        isTradeKnown = true
        val best = bestSkill(s, slot)
        if (best < 0) return
        val skill = s.humans.skill[slot * s.tree.nodes.size + best]
        val trade = factsOf(s.tree).nodePurpose[best].toInt()
        val gain = 1 + skill / BehaviourRates.TRADE_GAIN
        utility[trade] *= gain
        if (trade == TEACH) teachingGain = gain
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

    /** The node that they are most skilled in and that gives an action, -1 for none with any skill. What nobody knows has no skill. */
    private fun bestSkill(s: SimState, slot: Int): Int {
        val purposes = factsOf(s.tree).nodePurpose
        val skills = s.humans.skill
        val first = slot * purposes.size
        var best = -1
        var most = 0
        for (node in purposes.indices) {
            val skill = skills[first + node].toInt()
            if (skill > most && purposes[node] >= 0) {
                most = skill
                best = node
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
        val count = collect(s, slot, purpose, danger, day, factsOf(s.tree), ctx)
        return chooseBest(s, slot, purpose, count, effects, kept, day, ctx, rng)
    }

    /**
     * For food people do what is expected to bring the most of it, gathering included (spec 4.5). With little in store only the food of
     * today counts; with enough, they also do now and then what they know best, for the practice.
     */
    private fun chooseFood(s: SimState, slot: Int, danger: Boolean, kept: TileIndex, day: Day, ctx: SimContext, rng: Rng): Boolean {
        val count = collect(s, slot, Purpose.FOOD, danger, day, factsOf(s.tree), ctx)
        if (count == 0) return chooseInstinct(s, slot, Purpose.FOOD, danger, kept, day, ctx, rng)
        val group = day.groupOf[slot]
        val isSafe = foodDays(day, group) >= BehaviourRates.SAFE_FOOD_DAYS
        val practises = isSafe && rng.chance(BehaviourRates.PRACTICE)
        if (practises && chooseBest(s, slot, Purpose.FOOD, count, effects, kept, day, ctx, rng)) return true

        // To look for what could be gathered takes long, and is for nothing where an action brings more than gathering ever does
        val enough = forage.most() * outputOf(s, slot, day, physical = true)
        var some = false
        var plenty = false
        for (c in 0 until count) {
            food[c] = 0f
            plentiful[c] = 0f
            if (effects[c] <= 0f) continue
            val a = s.tree.actions[candidates[c]]
            val e = effects[c] * outputOf(s, slot, day, isPhysical(a.mode))
            val brings = checkNotNull(rules[a.mode.ordinal]).food(s, slot, a, e, isSafe, ctx)
            if (brings > enough) {
                plentiful[c] = brings
                plenty = true
            } else if (brings > 0f) {
                food[c] = brings
                some = true
            }
        }
        if (plenty && chooseBest(s, slot, Purpose.FOOD, count, plentiful, kept, day, ctx, rng)) return true
        if (some) {
            val wild = forage.find(s, day, slot, kept)
            val gathered = if (wild < 0) 0f else forage.expected(s, slot, day, wild)
            for (c in 0 until count) if (food[c] <= gathered) food[c] = 0f
        }
        return (some && chooseBest(s, slot, Purpose.FOOD, count, food, kept, day, ctx, rng)) ||
            chooseInstinct(s, slot, Purpose.FOOD, danger, kept, day, ctx, rng) ||
            chooseBest(s, slot, Purpose.FOOD, count, effects, kept, day, ctx, rng)
    }

    /** The food that each of the [candidates] brings: [plentiful] is more than gathering ever does, [food] more than it does today. */
    private var food = FloatArray(0)
    private var plentiful = FloatArray(0)

    /** Of the first [count] candidates that can be done now, the one with the highest [score]. */
    private fun chooseBest(
        s: SimState,
        slot: Int,
        purpose: Purpose,
        count: Int,
        score: FloatArray,
        kept: TileIndex,
        day: Day,
        ctx: SimContext,
        rng: Rng,
    ): Boolean {
        if (count == 0) return false

        // Equal effects are common among beginners. Each begins to look somewhere else, so they do not all take the same one
        val start = rng.int(count)
        var left = 0
        for (c in 0 until count) {
            // What is not within reach was only counted
            if (score[c] <= 0f) continue
            val turn = if (c >= start) c - start else c - start + count
            order[left++] = ((Int.MAX_VALUE - score[c].toRawBits()).toLong() shl 32) or (turn.toLong() shl 16) or c.toLong()
        }
        heapify(left)
        while (left > 0) {
            val best = (order[0] and 0xFFFF).toInt()
            order[0] = order[--left]
            sink(0, left)
            val a = s.tree.actions[candidates[best]]
            if (!checkNotNull(rules[a.mode.ordinal]).canStart(s, slot, a, ctx)) continue
            val target = targetOf(s, slot, a, day, ctx, rng)
            if (target >= 0 && isGoodTarget(s, slot, target, kept, day, ctx)) return set(s, slot, purpose, a.index, target)
        }
        return false
    }

    /** The candidates as a heap with the highest effect on top: most often one of the first will do, so they are not sorted. */
    private var order = LongArray(0)

    private fun heapify(count: Int) {
        for (i in count / 2 - 1 downTo 0) sink(i, count)
    }

    private fun sink(from: Int, count: Int) {
        val order = order
        val moved = order[from]
        var i = from
        while (true) {
            var child = 2 * i + 1
            if (child >= count) break
            if (child + 1 < count && order[child + 1] < order[child]) child++
            if (order[child] >= moved) break
            order[i] = order[child]
            i = child
        }
        order[i] = moved
    }

    /** Fills [candidates] with the actions for this purpose that they know and are old enough for, and returns how many there are. */
    private fun collect(s: SimState, slot: Int, purpose: Purpose, danger: Boolean, day: Day, facts: TreeFacts, ctx: SimContext): Int {
        if (candidates.size < s.tree.actions.size) {
            candidates = IntArray(s.tree.actions.size)
            effects = FloatArray(s.tree.actions.size)
            food = FloatArray(s.tree.actions.size)
            plentiful = FloatArray(s.tree.actions.size)
            order = LongArray(s.tree.actions.size)
        }
        val days = ageDays(s, slot)
        val tools = day.toolFactor(slot)
        val machines = day.machineFactor(slot)
        val h = s.humans
        val known = h.known
        val at = slot * KNOWN_WORDS
        val skills = slot * s.tree.nodes.size
        val strength = BehaviourRates.TRAIT_BASE + BehaviourRates.TRAIT_GAIN * h.traits[slot * TRAITS + Trait.STRENGTH.ordinal]
        val dexterity = BehaviourRates.TRAIT_BASE + BehaviourRates.TRAIT_GAIN * h.traits[slot * TRAITS + Trait.DEXTERITY.ordinal]
        var tags = 0
        var tagsKnown = false
        var count = 0
        for (i in facts.choiceStart[purpose.ordinal] until facts.choiceStart[purpose.ordinal + 1]) {
            if (known[at + facts.choiceWord[i]] and facts.choiceBit[i] == 0L || days < facts.choiceDays[i]) continue
            val mode = facts.choiceMode[i].toInt()
            if (rules[mode] == null) continue
            // With danger beside them people turn to arms or run. Law and forecasts can wait
            if (danger && purpose == Purpose.SAFETY && mode != ARM) continue
            if (!tagsKnown) {
                tags = day.tagsOf(s, slot, ctx)
                tagsKnown = true
            }
            val need = facts.choiceNeed[i]
            val too = facts.choiceNeedToo[i]
            if ((need != NO_NEED && need and tags == 0) || (too != NO_NEED && too and tags == 0) ||
                facts.choiceNeeds[i]?.let { !meets(it, tags) } == true
            ) {
                effects[count++] = 0f
                continue
            }
            val action = facts.choiceAction[i]
            var better = 0
            for (node in facts.improvers[action]) if (knows(h, slot, node)) better++
            val trait = when (facts.choiceTrait[i].toInt()) {
                1 -> strength
                2 -> dexterity
                else -> 1f
            }
            candidates[count] = action
            val skill = h.skill[skills + facts.choiceNode[i]].toInt()
            effects[count++] = effectFrom(facts.choiceTier[i], skill, better, trait, tools, if (facts.choiceMachine[i]) machines else 1f)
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
        return if (target < 0 && travels) journeys.destination(s, slot, day, ctx, rng) else target
    }

    private fun isGoodTarget(
        s: SimState,
        slot: Int,
        target: TileIndex,
        kept: TileIndex,
        day: Day,
        ctx: SimContext,
        within: Int = 0,
        isTied: Boolean = day.tied[slot],
    ): Boolean {
        val g = day.groupOf[slot]
        if (isTied && g >= 0 && distance(s.world.side, target, day.town(g).home) > BehaviourRates.HOME_RANGE + within) return false
        // Memories are costly to look through. Whoever goes on where they were has no new reason to
        if (target != kept && target != s.humans.tile[slot] && journeys.isBadPlace(s, slot, target)) return false
        return walker.canReach(s, slot, target, ctx, within)
    }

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

            Purpose.TRAVEL -> journeys.destination(s, slot, day, ctx, rng)

            Purpose.MAKE, Purpose.STUDY -> if (day.neighbours.hasCompany(here, slot)) here else -1

            Purpose.TEACH -> here

            Purpose.RECORD, Purpose.POWER -> -1
        }
        if (target < 0) return false
        val within = if (purpose == Purpose.FOOD) BehaviourRates.FORAGE_RANGE else 0
        // No child at home holds back a parched mother who goes to water (spec 4.5)
        val isTied = day.tied[slot] && !(purpose == Purpose.WATER && needOf(s, slot, Need.THIRST) >= BehaviourRates.PRESSING_THIRST)
        if (purpose != Purpose.SAFETY && !isGoodTarget(s, slot, target, kept, day, ctx, within, isTied)) return false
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

    // ---- Home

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
        // Within 5 tiles, but the water between is too wide to go round
        val cutOff = away <= BehaviourRates.HOME_RANGE && !day.isOnHomeGround(s, g, s.humans.tile[slot])
        if (!cutOff && away <= if (tired) BehaviourRates.HOME_RANGE else reachOf(s, slot)) return false
        if (walker.getsHome(s, slot, home, ctx)) return set(s, slot, Purpose.TRAVEL, -1, home)
        val lonely = needOf(s, slot, Need.SOCIAL) >= BehaviourRates.LONELY
        if (rng.chance(if (lonely) BehaviourRates.CUT_OFF_LEAVES * BehaviourRates.LONELY_LEAVES else BehaviourRates.CUT_OFF_LEAVES)) {
            s.humans.settlement[slot] = -1
        }
        return tired && rest(s, slot)
    }

    /**
     * Whether the thirsty, who have no water here, do better to go on home than to turn to the nearest water: if home has water and is no more than a day further.
     * Those who turned back on every way through dry land would never get across it.
     */
    private fun drinksAtHome(s: SimState, slot: Int, day: Day, ctx: SimContext): Boolean {
        val g = day.groupOf[slot]
        if (g < 0) return false
        val home = day.town(g).home
        val here = s.humans.tile[slot]
        if (here == home) return false
        val back = ctx.resources.distance(ResourceTag.FRESH_WATER, here) - BehaviourRates.WATER_RANGE
        return walker.stepsToWaterOnWay(s, slot, home, day, ctx) <= back + BehaviourRates.TILES_A_DAY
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

    private companion object {
        const val FULL = 100f

        /** The gain of a trade at a skill of 100. */
        const val MOST_GAIN = 1 + FULL / BehaviourRates.TRADE_GAIN
        val TEACH = Purpose.TEACH.ordinal
        val ARM = Mode.ARM.ordinal
        val PURPOSES = Purpose.entries.toTypedArray()

        /** What a point of each need is worth, in the order of [Purpose] (spec 4.5). */
        val WORTH = floatArrayOf(1.2f, 1.3f, 1.2f, 0.6f, 0.9f, 1f, 0.5f, 0.5f, 0.4f, 0.6f, 0.5f, 0.5f)
    }
}
