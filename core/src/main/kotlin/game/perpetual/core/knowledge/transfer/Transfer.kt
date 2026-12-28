package game.perpetual.core.knowledge

import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

fun grant(s: SimState, human: Int, node: Int, ctx: SimContext): IntArray = TODO("B11")

fun forget(s: SimState, human: Int, node: Int): IntArray = TODO("B11")

fun teach(s: SimState, teacher: Int, learner: Int, node: Int, ctx: SimContext): Boolean = TODO("B11")

fun practise(s: SimState, slot: Int, node: Int, days: Float): Unit = TODO("B11")
