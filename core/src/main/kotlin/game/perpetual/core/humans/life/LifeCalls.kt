package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.behaviour.bestEffect as bestEffectOf
import game.perpetual.core.behaviour.canDo as canDoOf

/** The functions of other modules (spec 13.1) that birth and death use, behind one door so that a test can stand in. */
internal interface LifeCalls {
    fun randomGenes(rng: Rng): Genes = game.perpetual.core.humans.randomGenes(rng)

    fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes = game.perpetual.core.humans.inheritGenes(a, b, rng)

    fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String = game.perpetual.core.humans.makeName(rng, taken, parent)

    fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext): Float = bestEffectOf(s, slot, mode, ctx)

    fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = canDoOf(s, slot, a, ctx)

    fun onDeath(s: SimState, id: Int, cause: DeathCause, ctx: SimContext) = game.perpetual.core.perpetual.onDeath(s, id, cause, ctx)

    fun claimSoul(s: SimState): Int = game.perpetual.core.perpetual.claimSoul(s)

    fun releaseSoul(s: SimState, soul: Int) = game.perpetual.core.perpetual.releaseSoul(s, soul)

    fun inhabit(s: SimState, child: Int, soul: Int) = game.perpetual.core.perpetual.inhabit(s, child, soul)

    fun setPerpetual(s: SimState, human: Int, value: Boolean, ctx: SimContext) =
        game.perpetual.core.perpetual.setPerpetual(s, human, value, ctx)
}

/** The calls of the game itself. */
internal object RealCalls : LifeCalls
