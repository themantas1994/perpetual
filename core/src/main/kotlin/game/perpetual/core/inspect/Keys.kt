package game.perpetual.core.inspect

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.SimState

/** The top of a material's or a water body's property, of a tolerance and of a temper. */
internal const val PROPERTY = 10f

/** The top of what a tile, a site, health and a need are measured in. */
internal const val PERCENT = 100f

/** The string key of an enum entry: `STONE_HOUSE` is `stoneHouse`. */
internal fun key(entry: Enum<*>): String = entry.name.split('_')
    .joinToString("") { word -> word.lowercase().replaceFirstChar(Char::uppercaseChar) }
    .replaceFirstChar(Char::lowercaseChar)

internal fun nodeKey(s: SimState, node: Int): String = "node:" + s.tree.nodes[node].id

/** What a value of `Humans.doing` means: one of the instincts, then the actions. */
internal fun deedKey(s: SimState, deed: Int): String = if (deed < Instinct.entries.size) {
    "instinct:" + key(Instinct.entries[deed])
} else {
    "action:" + s.tree.actions[deed - Instinct.entries.size].id
}
