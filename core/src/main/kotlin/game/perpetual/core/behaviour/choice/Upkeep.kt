package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** Mending homes and walls: any day of `make` or `shelter` work gives back some of their condition (spec 4.8). */
internal class Upkeep {
    /** By group: the most worn home or wall, looked for when somebody first mends that day. -1 if all are whole. */
    private var worn = IntArray(0)
    private var known = BooleanArray(0)

    fun beginDay(s: SimState, groups: Int) {
        if (worn.size < groups) {
            worn = IntArray(groups * 2)
            known = BooleanArray(groups * 2)
        }
        known.fill(false, 0, groups)
    }

    /** Gives [points] of condition back to the most worn home or wall of this person's settlement. */
    fun mend(s: SimState, slot: Int, day: Day, points: Float, rng: Rng) {
        val group = day.groupOf[slot]
        if (group < 0) return
        val tile = wornIn(s, day, group)
        if (tile < 0) return
        val condition = minOf(WHOLE, s.world.siteCondition[tile] + byChance(rng, points))
        s.world.siteCondition[tile] = condition.toByte()
        if (condition == WHOLE) known[group] = false
    }

    private fun wornIn(s: SimState, day: Day, group: Int): TileIndex {
        if (known[group]) return worn[group]
        known[group] = true
        var worst = -1
        forTilesNear(s.world.side, day.town(group).home, BehaviourRates.TOWN_RANGE) { t ->
            if (isHomeOrWall(s, t) && s.world.siteCondition[t] < if (worst < 0) WHOLE else s.world.siteCondition[worst].toInt()) worst = t
        }
        worn[group] = worst
        return worst
    }

    private companion object {
        const val WHOLE = 100
    }
}

internal fun isHomeOrWall(s: SimState, tile: TileIndex): Boolean =
    isHome(s, tile) || s.world.siteType[tile].toInt() == SiteType.WALL.ordinal

/** Whether this is a water tile that has no bridge. */
internal fun isInWater(s: SimState, tile: TileIndex): Boolean =
    s.world.water[tile].toInt() != 0 && s.world.siteType[tile].toInt() != SiteType.BRIDGE.ordinal

/** The tiles within [range] of [centre], itself included, in the order of their index. */
internal inline fun forTilesNear(side: Int, centre: TileIndex, range: Int, action: (TileIndex) -> Unit) {
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
        for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) action(ny * side + nx)
    }
}
