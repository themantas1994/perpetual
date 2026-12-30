package game.perpetual.core.perpetual

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem

/**
 * The perpetual system's place in a tick (spec 13.2). Nothing in spec 7 happens with the passing of days: a soul moves at a death
 * ([onDeath]), at a conception ([claimSoul]), at a birth ([inhabit]) and by a command ([setPerpetual]), all called by whoever
 * makes that happen. That a Perpetual does not die of old age or lose strength, memories or skills is in the systems that do
 * those things.
 */
class PerpetualSystem : SimSystem {
    override val name: String = "perpetual"

    override fun update(state: SimState, ctx: SimContext) = Unit
}
