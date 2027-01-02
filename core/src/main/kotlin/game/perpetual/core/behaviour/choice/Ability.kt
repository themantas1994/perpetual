package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait

/** Whether they are here, know [a], are old enough and have what it needs within reach (spec 4.5, 4.7, 5.5). */
fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean =
    isAble(s, slot, a) && hasInReach(s.tree.nodes[a.givenBy].needs, s, slot, ctx)

/** How much a day of [a] does (spec 4.6). Age, sickness and tiredness are not in it: they lower a day's output (4.7). */
fun effect(s: SimState, slot: Int, a: ActionDef): Float {
    val town = s.settlement(s.humans.settlement[slot])
    val tools = if (town == null) 1f else toolFactor(town.toolLevel)
    val machines = if (town == null || !isMachineWork(a.mode)) 1f else machineFactor(town.aid[Aid.MACHINES.ordinal])
    return effectWith(s, factsOf(s.tree), slot, a, tools, machines)
}

/** How far they can fetch from, in tiles (spec 4.5). */
fun reachOf(s: SimState, slot: Int): Int {
    val facts = factsOf(s.tree)
    val h = s.humans
    return when {
        knows(h, slot, facts.jetEngine) -> s.world.side
        knows(h, slot, facts.railway) -> BehaviourRates.REACH_RAILWAY
        knows(h, slot, facts.keelShip) -> BehaviourRates.REACH_SHIP
        knows(h, slot, facts.wheel) -> BehaviourRates.REACH_WHEEL
        else -> BehaviourRates.REACH_ON_FOOT
    }
}

/** The best effect of this [mode] that they can have now, 0 for none. */
fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext): Float {
    val action = bestAction(s, slot, mode, ctx, afloat = false)
    return if (action < 0) 0f else effect(s, slot, s.tree.actions[action])
}

/**
 * The action behind [bestEffect], -1 for none. Between equals the first of the tree. Out at sea what a boat is made of is out of
 * reach, but it was needed only to set out: [afloat] asks for what they know and are old enough for.
 */
internal fun bestAction(s: SimState, slot: Int, mode: Mode, ctx: SimContext, afloat: Boolean): Int {
    val facts = factsOf(s.tree)
    if (!anyKnown(s.humans.known, slot * KNOWN_WORDS, facts.modeNodes, mode.ordinal * KNOWN_WORDS)) return -1
    var best = -1
    var most = 0f
    for (i in facts.byMode[mode.ordinal]) {
        val a = s.tree.actions[i]
        if (!isAble(s, slot, a)) continue
        // Tools and machines are the same for all actions of a mode
        val e = effectWith(s, facts, slot, a, 1f, 1f)
        if (e > most && (afloat || hasInReach(s.tree.nodes[a.givenBy].needs, s, slot, ctx))) {
            most = e
            best = i
        }
    }
    return best
}

internal fun knows(h: Humans, slot: Int, node: Int): Boolean =
    node >= 0 && h.known[slot * KNOWN_WORDS + (node ushr 6)] and (1L shl (node and 63)) != 0L

/** [canDo] without the look at resources. */
internal fun isAble(s: SimState, slot: Int, a: ActionDef): Boolean {
    val h = s.humans
    return knows(h, slot, a.givenBy) &&
        h.health[slot] > 0 &&
        h.awayUntil[slot] <= s.tick &&
        ageDays(s, slot) >= s.tree.nodes[a.givenBy].minAge * Limits.DAYS_PER_YEAR
}

/** Whether each group of [needs] has a tag within reach of the person, or of their home while they are near it (spec 5.5). */
private fun hasInReach(needs: IntArray, s: SimState, slot: Int, ctx: SimContext): Boolean {
    if (needs.isEmpty()) return true
    val reach = reachOf(s, slot)
    val here = s.humans.tile[slot]
    val town = s.settlement(s.humans.settlement[slot])
    var tags = 0
    if (town != null && distance(s.world.side, here, town.home) <= BehaviourRates.HOME_RANGE) {
        tags = ctx.resources.mask(town.home, reach)
        if (meets(needs, tags)) return true
    }
    return meets(needs, tags or ctx.resources.mask(here, reach))
}

internal fun meets(needs: IntArray, tags: Int): Boolean {
    for (group in needs) if (group and tags == 0) return false
    return true
}

internal fun ageDays(s: SimState, slot: Int): Int = s.tick - s.humans.bornTick[slot]

/** How strong the body is at this age, from 0 to 1 (spec 4.7). A Perpetual's stays as it was at 30 (7.1). */
internal fun bodyFactor(s: SimState, slot: Int): Float {
    var years = ageDays(s, slot) / Limits.DAYS_PER_YEAR.toFloat()
    if (s.humans.soul[slot] >= 0) years = minOf(years, BehaviourRates.PERPETUAL_AGE.toFloat())
    return when {
        years < BehaviourRates.ADULT_AGE -> maxOf(0f, years / BehaviourRates.ADULT_AGE)

        years <= BehaviourRates.PRIME_AGE_END -> 1f

        years <= BehaviourRates.OLD_AGE -> between(
            years,
            BehaviourRates.PRIME_AGE_END,
            1f,
            BehaviourRates.OLD_AGE,
            BehaviourRates.OLD_STRENGTH,
        )

        years <= BehaviourRates.OLDEST_AGE ->
            between(years, BehaviourRates.OLD_AGE, BehaviourRates.OLD_STRENGTH, BehaviourRates.OLDEST_AGE, BehaviourRates.OLDEST_STRENGTH)

        else -> BehaviourRates.OLDEST_STRENGTH
    }
}

/** What a person manages of a day's work: less when very young or old if it is the body's work, worn out or sick (spec 4.3, 4.7). */
internal fun outputOf(s: SimState, slot: Int, day: Day, physical: Boolean): Float {
    var output = if (physical) bodyFactor(s, slot) else 1f
    if (needOf(s, slot, Need.FATIGUE) >= BehaviourRates.WORN_OUT) output *= BehaviourRates.TIRED_OUTPUT
    if (s.humans.infection[slot] >= 0) output *= BehaviourRates.SICK_OUTPUT
    val group = day.groupOf[slot]
    // Light gives a tenth more time to work (spec 4.8)
    if (group >= 0) output *= 1 + day.town(group).aid[Aid.LIGHT.ordinal]
    return output
}

/** On the line from [low] at [from] to [high] at [to]. */
private fun between(x: Float, from: Int, low: Float, to: Int, high: Float): Float = low + (high - low) * (x - from) / (to - from)

/** [effect] with the factors of the settlement given, which are costly to work out for each action. */
internal fun effectWith(s: SimState, facts: TreeFacts, slot: Int, a: ActionDef, tools: Float, machines: Float): Float {
    val h = s.humans
    var better = 0
    for (node in facts.improvers[a.index]) if (knows(h, slot, node)) better++
    val skill = h.skill[slot * s.tree.nodes.size + a.givenBy].toInt()
    return effectFrom(TIER[a.tier], skill, better, traitFactor(h, slot, a.mode), tools, machines)
}

/** The formula of spec 4.6 from what it is made of. [better] is the number of known nodes that make the action better. */
internal fun effectFrom(tier: Float, skill: Int, better: Int, trait: Float, tools: Float, machines: Float): Float =
    tier * (0.5f + skill / 100f) * (1 + BehaviourRates.BETTER_GAIN * minOf(BehaviourRates.MOST_BETTER, better)) * trait * tools * machines

internal fun toolFactor(toolLevel: Float): Float = 1 + BehaviourRates.TOOL_GAIN * toolLevel

internal fun machineFactor(power: Float): Float =
    if (power <= 0f) 1f else 1 + BehaviourRates.MACHINE_GAIN * (StrictMath.log(1.0 + power) / LOG_2).toFloat()

/** The factor of strength or of dexterity, whichever the work asks for (spec 4.2). */
private fun traitFactor(h: Humans, slot: Int, mode: Mode): Float {
    val trait = WORK_TRAIT[mode.ordinal]
    return if (trait < 0) 1f else BehaviourRates.TRAIT_BASE + BehaviourRates.TRAIT_GAIN * h.traits[slot * TRAITS + trait]
}

internal fun isMachineWork(mode: Mode): Boolean = MACHINE_WORK and (1L shl mode.ordinal) != 0L

/** Whether the strength of the body limits a day of this mode (spec 4.7). */
internal fun isPhysical(mode: Mode): Boolean = PHYSICAL and (1L shl mode.ordinal) != 0L

internal const val TRAITS = 8

internal fun tierOf(a: ActionDef): Float = TIER[a.tier]

/** 0 for no trait, 1 for strength, 2 for dexterity. */
internal fun traitKind(mode: Mode): Byte = when (WORK_TRAIT[mode.ordinal]) {
    Trait.STRENGTH.ordinal -> 1
    Trait.DEXTERITY.ordinal -> 2
    else -> 0
}

private val TIER = floatArrayOf(1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4.5f, 6f, 8f, 10f)
private val LOG_2 = StrictMath.log(2.0)

private fun modes(vararg modes: Mode): Long = modes.fold(0L) { set, mode -> set or (1L shl mode.ordinal) }

private val MACHINE_WORK = modes(Mode.FARM, Mode.CRAFT, Mode.SMELT, Mode.EXTRACT, Mode.FACTORY, Mode.BUILD_HOME)

/** Carrying, digging and building. The strength of a fighter counts in the fight itself (4.14), not in ARM. */
private val STRONG_WORK = modes(
    Mode.FARM,
    Mode.CARRY,
    Mode.SUPPLY_WATER,
    Mode.BUILD_HOME,
    Mode.BUILD_AID,
    Mode.RESHAPE,
    Mode.BUILD_WAY,
    Mode.EXTRACT,
)

/** Crafts, hunting and healing. */
private val SKILFUL_WORK = modes(
    Mode.HARVEST_ANIMAL,
    Mode.INSULATE,
    Mode.TREAT,
    Mode.CRAFT,
    Mode.SMELT,
    Mode.FACTORY,
)

/** Work of the mind, the voice or the hand alone. Everything else is physical. */
private val PHYSICAL = modes(
    Mode.HABITAT,
    Mode.TREAT,
    Mode.PREVENT,
    Mode.MIDWIFE,
    Mode.SLOW_AGEING,
    Mode.ORDER,
    Mode.FORESEE,
    Mode.TRADE,
    Mode.SPACE,
    Mode.RECORD,
    Mode.LEDGER,
    Mode.LINK,
    Mode.TALK,
    Mode.CLASS,
    Mode.BROADCAST,
    Mode.STUDY,
    Mode.COMPUTE,
).inv()

/** By mode the ordinal of the trait, -1 for none. */
private val WORK_TRAIT = IntArray(Mode.entries.size) { mode ->
    when {
        STRONG_WORK and (1L shl mode) != 0L -> Trait.STRENGTH.ordinal
        SKILFUL_WORK and (1L shl mode) != 0L -> Trait.DEXTERITY.ordinal
        else -> -1
    }
}
