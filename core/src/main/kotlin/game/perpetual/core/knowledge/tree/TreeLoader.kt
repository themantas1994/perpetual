package game.perpetual.core.knowledge

import game.perpetual.core.contracts.TechTree

object TreeLoader {
    /** Throws [TreeError] if the file breaks a rule of spec 5.1. */
    fun load(json: String): TechTree = TODO("B9")
}

class TreeError(val nodeId: String, val reason: String) : Exception("$nodeId: $reason")
