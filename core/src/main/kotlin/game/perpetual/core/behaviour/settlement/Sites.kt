package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** What time does to homes, walls and fields (spec 4.8), whoever they belong to. */
internal class Sites {
    fun age(s: SimState, rng: Rng) {
        val world = s.world
        var anyAcid = false
        for (i in world.bodies.indices) anyAcid = anyAcid || world.bodies[i].acid > SettlementRates.HARMLESS_ACID
        val north = fieldDay(s.tick % Limits.DAYS_PER_YEAR, SettlementRates.NORTH_WINDOW)
        val south = fieldDay(s.tick % Limits.DAYS_PER_YEAR, SettlementRates.SOUTH_WINDOW)
        val field = SiteType.FIELD.ordinal.toByte()
        for (t in 0 until world.tiles) {
            if (world.siteType[t] == NONE) continue
            if (world.siteType[t] == field) {
                changeField(s, t, if (2 * (t / world.side) < world.side) north else south)
            } else if (isHomeOrWall(s, t)) {
                val chance = SettlementRates.DECAY * if (anyAcid && isBesideAcid(s, t)) SettlementRates.ACID_DECAY else 1f
                if (rng.chance(chance)) wear(s, t)
            }
        }
    }

    /** What happens to fields on this day of the year in a half whose harvest begins on day [window]. */
    private fun fieldDay(day: Int, window: Int): Int = when (day) {
        window - 1 -> RESTS
        window + SettlementRates.WINDOW_DAYS - 1 -> ENDS
        else -> NOTHING
    }

    /** Without any work since the last window a field has rested. A crop still there when the window ends is lost. */
    private fun changeField(s: SimState, t: TileIndex, change: Int) {
        val world = s.world
        if (change == ENDS) {
            world.tended[t] = 0
        } else if (change == RESTS && world.tended[t] <= 0) {
            world.fatigue[t] = maxOf(0, world.fatigue[t] - SettlementRates.REST).toByte()
        }
    }

    private fun isBesideAcid(s: SimState, tile: TileIndex): Boolean {
        forTilesNear(s.world.side, tile, 1) { t ->
            val water = s.world.water[t].toInt() and 0xFF
            if (water != 0 && checkNotNull(s.world.body(water)).acid > SettlementRates.HARMLESS_ACID) return true
        }
        return false
    }

    private fun wear(s: SimState, t: TileIndex) {
        val world = s.world
        if (--world.siteCondition[t] > 0) return
        world.siteType[t] = NONE
        world.siteLevel[t] = 0
        world.siteCondition[t] = 0
        world.tended[t] = 0
    }

    private companion object {
        const val NONE: Byte = 0
        const val NOTHING = 0
        const val RESTS = 1
        const val ENDS = 2
    }
}
