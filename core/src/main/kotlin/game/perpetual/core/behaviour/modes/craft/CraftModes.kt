package game.perpetual.core.behaviour

import game.perpetual.core.behaviour.craft.BuiltCraftParts
import game.perpetual.core.behaviour.craft.craftRules
import game.perpetual.core.contracts.Mode

/**
 * The rules of CROSS_WATER to ELECTRIC. Each call makes a new set, with its own room to count in, so that two simulations never
 * share any.
 */
val craftModes: Map<Mode, ModeRule> get() = craftRules(BuiltCraftParts)
