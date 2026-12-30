package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** What the rules ask of the packages that others build. Tests give answers of their own. */
internal interface LifeParts {
    fun effect(s: SimState, slot: Int, a: ActionDef): Float

    fun reachOf(s: SimState, slot: Int): Int

    fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext): Boolean

    fun handle(s: SimState, slot: Int, tile: Int)

    fun meet(s: SimState, a: Int, b: Int)

    fun changeBond(s: SimState, a: Int, b: Int, by: Float)
}

/** The game's own. */
internal object BuiltLifeParts : LifeParts {
    override fun effect(s: SimState, slot: Int, a: ActionDef): Float = game.perpetual.core.behaviour.effect(s, slot, a)

    override fun reachOf(s: SimState, slot: Int): Int = game.perpetual.core.behaviour.reachOf(s, slot)

    override fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext): Boolean =
        game.perpetual.core.knowledge.learn(s, slot, node, ctx)

    override fun handle(s: SimState, slot: Int, tile: Int) = game.perpetual.core.knowledge.handle(s, slot, tile)

    override fun meet(s: SimState, a: Int, b: Int) = game.perpetual.core.knowledge.meet(s, a, b)

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = game.perpetual.core.humans.changeBond(s, a, b, by)
}

/** One rule for each mode from HARVEST_ANIMAL to FORESEE, in the order of [Mode]. */
internal fun lifeRules(parts: LifeParts): Map<Mode, ModeRule> {
    val tally = Tally()
    return Mode.entries.subList(0, Mode.FORESEE.ordinal + 1).associateWith { ruleFor(it, parts, tally) }
}

private fun ruleFor(mode: Mode, parts: LifeParts, tally: Tally): ModeRule = when (mode) {
    Mode.HARVEST_ANIMAL -> HarvestRule(parts, tally)
    Mode.FARM -> FarmRule(parts, tally)
    Mode.HERD -> HerdRule(parts, tally)
    Mode.PREPARE -> PrepareRule(parts, tally)
    Mode.PRESERVE -> PreserveRule(parts, tally)
    Mode.CARRY -> CarryRule(parts, tally)
    Mode.TRACK -> TrackRule(parts, tally)
    Mode.TRADE -> TradeRule(parts, tally)
    Mode.SUPPLY_WATER -> SupplyWaterRule(parts, tally)
    Mode.CLEAN_WATER -> CleanWaterRule(parts, tally)
    Mode.FIRE -> FireRule(parts, tally)
    Mode.INSULATE -> InsulateRule(parts, tally)
    Mode.BUILD_HOME -> BuildHomeRule(parts, tally)
    Mode.BUILD_AID -> BuildAidRule(parts, tally)
    Mode.HABITAT -> HabitatRule(parts, tally)
    Mode.RESHAPE -> ReshapeRule(parts, tally)
    Mode.TREAT -> TreatRule(parts, tally)
    Mode.PREVENT -> PreventRule(parts, tally)
    Mode.MIDWIFE -> MidwifeRule(parts, tally)
    Mode.CLEAN_AIR -> CleanAirRule(parts, tally)
    Mode.SLOW_AGEING -> SlowAgeingRule(parts, tally)
    Mode.ARM -> ArmRule(parts, tally)
    Mode.GUARD -> GuardRule(parts, tally)
    Mode.ORDER -> OrderRule(parts, tally)
    Mode.FORESEE -> ForeseeRule(parts, tally)
    else -> error("$mode is not one of these")
}
