package game.perpetual.app.session

import game.perpetual.core.contracts.SimState

private const val MAX_PINS = 20

/**
 * Pins or unpins a person (spec 10.6). Up to 20 are pinned; one more pushes out the dead one pinned longest ago. False if all 20
 * are alive.
 */
internal fun setPin(state: SimState, human: Int, on: Boolean): Boolean {
    val pins = state.pins
    if (!on) {
        pins.remove(human)
        return true
    }
    if (human in pins) return true
    if (pins.size >= MAX_PINS) {
        val dead = pins.indexOfFirst { state.humans.slotOf(it) < 0 }
        if (dead < 0) return false
        pins.removeAt(dead)
    }
    pins.add(human)
    return true
}
