package game.perpetual.core.nature

import game.perpetual.core.behaviour.bestEffect
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream

/**
 * One day of plants and animals (spec 3). It runs after the weather and before people act.
 *
 * [arms] is the best effect of a mode that the person in a slot can have now; it is asked only about people who know an ARM action.
 */
class NatureSystem(arms: (SimState, Int, Mode, SimContext) -> Float = ::bestEffect) : SimSystem {
    override val name: String = "nature"

    private val plants = PlantGrowth()
    private val animals = AnimalLife(arms)

    override fun update(state: SimState, ctx: SimContext) {
        val rng = ctx.rng(Stream.NATURE)
        decay(state)
        plants.update(state, ctx, rng)
        animals.update(state, ctx, rng)
    }

    /** What the dead left lies for 30 days (spec 3.4). */
    private fun decay(state: SimState) {
        val world = state.world
        for (t in 0 until world.tiles) {
            if (world.carrion[t] == NOTHING) continue
            if (world.carrionDays[t] >= NatureRates.CARRION_DAYS - 1) {
                world.carrion[t] = NOTHING
                world.carrionDays[t] = NOTHING
            } else {
                world.carrionDays[t]++
            }
        }
    }

    private companion object {
        const val NOTHING: Byte = 0
    }
}
