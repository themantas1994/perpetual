package game.perpetual.core.behaviour

import game.perpetual.core.behaviour.life.BuiltLifeParts
import game.perpetual.core.behaviour.life.lifeRules
import game.perpetual.core.contracts.Mode

/**
 * The rules of HARVEST_ANIMAL to FORESEE. Each call makes a new set, with its own room to count in, so that two simulations never
 * share any.
 */
val lifeModes: Map<Mode, ModeRule> get() = lifeRules(BuiltLifeParts)
