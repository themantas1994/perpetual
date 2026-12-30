package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** What violence asks of the packages that others build. Tests give answers of their own. */
internal interface ViolenceParts {
    fun bondBetween(s: SimState, a: Int, b: Int): Float

    fun changeBond(s: SimState, a: Int, b: Int, by: Float)

    /** The best ARM effect the person can have now. Asked only of those who know an ARM action. */
    fun armsEffect(s: SimState, slot: Int, ctx: SimContext): Float
}

/** The game's own. */
internal object BuiltViolenceParts : ViolenceParts {
    override fun bondBetween(s: SimState, a: Int, b: Int): Float = game.perpetual.core.humans.bondBetween(s, a, b)

    override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = game.perpetual.core.humans.changeBond(s, a, b, by)

    override fun armsEffect(s: SimState, slot: Int, ctx: SimContext): Float = bestEffect(s, slot, Mode.ARM, ctx)
}
