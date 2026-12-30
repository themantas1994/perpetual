package game.perpetual.core.behaviour

import game.perpetual.core.behaviour.craft.BuiltCraftParts
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/** `1 + E/2` of MOVE_FAST. */
fun landSpeedFactor(s: SimState, slot: Int, ctx: SimContext): Float =
    game.perpetual.core.behaviour.craft.landSpeedFactor(s, slot, ctx, BuiltCraftParts)

/** Tiles a day, 0 if they cannot cross water. */
fun waterSpeed(s: SimState, slot: Int, ctx: SimContext): Float =
    game.perpetual.core.behaviour.craft.waterSpeed(s, slot, ctx, BuiltCraftParts)

/** How many tiles from land they can go. */
fun waterRange(s: SimState, slot: Int, ctx: SimContext): Int = game.perpetual.core.behaviour.craft.waterRange(s, slot, ctx, BuiltCraftParts)
