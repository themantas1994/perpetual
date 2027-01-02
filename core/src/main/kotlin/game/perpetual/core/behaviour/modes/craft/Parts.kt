package game.perpetual.core.behaviour.craft

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.knowledge.NextNodes

/** What the rules ask of the packages that others build. Tests give answers of their own. */
internal interface CraftParts {
    fun effect(s: SimState, slot: Int, a: ActionDef): Float

    fun reachOf(s: SimState, slot: Int): Int

    fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean

    fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean

    fun handle(s: SimState, slot: Int, tile: Int)

    fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int

    /** Tells whom a teacher has nothing for, so that [nextLesson] need not be asked. Null if that is not known. */
    fun nextNodes(s: SimState): NextNodes? = null

    fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean
}

/** The game's own. */
internal object BuiltCraftParts : CraftParts {
    override fun effect(s: SimState, slot: Int, a: ActionDef): Float = game.perpetual.core.behaviour.effect(s, slot, a)

    override fun reachOf(s: SimState, slot: Int): Int = game.perpetual.core.behaviour.reachOf(s, slot)

    override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean =
        game.perpetual.core.behaviour.canDo(s, slot, a, ctx)

    override fun learn(s: SimState, learner: Int, node: Int, ctx: SimContext): Boolean =
        game.perpetual.core.knowledge.learn(s, learner, node, ctx)

    override fun handle(s: SimState, slot: Int, tile: Int) = game.perpetual.core.knowledge.handle(s, slot, tile)

    override fun nextLesson(s: SimState, teacher: Int, learner: Int, ctx: SimContext): Int =
        game.perpetual.core.knowledge.nextLesson(s, teacher, learner, ctx)

    override fun nextNodes(s: SimState): NextNodes = game.perpetual.core.knowledge.nextNodes(s.tree)

    override fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean =
        game.perpetual.core.knowledge.teach(s, teacher, learner, node, ctx)
}

/** One rule for each mode from CROSS_WATER to ELECTRIC, in the order of [Mode]. Without [keeps] every answer is looked up anew. */
internal fun craftRules(parts: CraftParts, keeps: Boolean = true): Map<Mode, ModeRule> {
    val day = CraftDay(keeps)
    return Mode.entries.subList(Mode.CROSS_WATER.ordinal, Mode.entries.size).associateWith { ruleFor(it, parts, day) }
}

private fun ruleFor(mode: Mode, parts: CraftParts, day: CraftDay): ModeRule = when (mode) {
    Mode.CROSS_WATER -> CrossWaterRule(parts, day)
    Mode.MOVE_FAST -> MoveFastRule(parts, day)
    Mode.BUILD_WAY -> WayRule(parts, day)
    Mode.SPACE -> SpaceRule(parts, day)
    Mode.EXTRACT -> ExtractRule(parts, day)
    Mode.CRAFT -> ToolRule(parts, day)
    Mode.SMELT -> SmeltRule(parts, day)
    Mode.FACTORY -> FactoryRule(parts, day)
    Mode.RECORD -> RecordRule(parts, day)
    Mode.LEDGER -> LedgerRule(parts, day)
    Mode.LINK -> LinkRule(parts, day)
    Mode.TALK -> TalkRule(parts, day)
    Mode.CLASS -> ClassRule(parts, day)
    Mode.BROADCAST -> BroadcastRule(parts, day)
    Mode.STUDY -> StudyRule(parts, day)
    Mode.COMPUTE -> ComputeRule(parts, day)
    Mode.FUEL_MAKE -> FuelRule(parts, day)
    Mode.MACHINE -> MachineRule(parts, day)
    Mode.ELECTRIC -> PowerRule(parts, day)
    else -> error("$mode is not one of these")
}
