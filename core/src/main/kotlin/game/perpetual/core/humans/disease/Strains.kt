package game.perpetual.core.humans

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimState

/** Makes a new strain and returns its slot, or -1 if all 8 are in use. */
fun startStrain(s: SimState, rng: Rng, route: Route? = null): Int = TODO("B6")

/** False if the person in this [slot] is immune or already sick. */
fun infect(s: SimState, slot: Int, strain: Int): Boolean = TODO("B6")
