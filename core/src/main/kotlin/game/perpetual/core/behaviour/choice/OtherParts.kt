package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/** What choosing and settling ask of the packages that others build. Tests give answers of their own. */
internal interface OtherParts {
    fun practise(s: SimState, slot: Int, node: Int, days: Float)

    fun lookAround(s: SimState, slot: Int)

    fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float

    fun changeBond(s: SimState, a: Int, b: Int, by: Float)

    fun dreamHome(s: SimState, human: Int): TileIndex

    /** Asked only for those who know a MOVE_FAST action, and the two for water only for those who know a CROSS_WATER action. */
    fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float

    fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float

    fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int

    fun makeName(rng: Rng, taken: (String) -> Boolean): String
}

/** The game's own. */
internal object BuiltParts : OtherParts {
    override fun practise(s: SimState, slot: Int, node: Int, days: Float) = game.perpetual.core.knowledge.practise(s, slot, node, days)

    override fun lookAround(s: SimState, slot: Int) = game.perpetual.core.knowledge.lookAround(s, slot)

    override fun feelingAt(s: SimState, human: Int, tile: TileIndex): Float = game.perpetual.core.humans.feelingAt(s, human, tile)

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = game.perpetual.core.humans.changeBond(s, a, b, by)

    override fun dreamHome(s: SimState, human: Int): TileIndex = game.perpetual.core.perpetual.dreamHome(s, human)

    override fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float =
        game.perpetual.core.behaviour.landSpeedFactor(s, slot, ctx)

    override fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float = game.perpetual.core.behaviour.waterSpeed(s, slot, ctx)

    override fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int = game.perpetual.core.behaviour.waterRange(s, slot, ctx)

    override fun makeName(rng: Rng, taken: (String) -> Boolean): String = game.perpetual.core.humans.makeName(rng, taken, null)
}
