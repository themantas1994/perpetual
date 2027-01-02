package game.perpetual.core.god

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** What the commands ask of knowledge transfer, which B11 builds. Tests give answers of their own. */
internal interface GodParts {
    fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray

    fun forget(s: SimState, human: Int, node: Int): IntArray
}

/** The game's own. */
internal object BuiltGodParts : GodParts {
    override fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray =
        game.perpetual.core.knowledge.grant(s, human, node, ctx)

    override fun forget(s: SimState, human: Int, node: Int): IntArray = game.perpetual.core.knowledge.forget(s, human, node)
}
