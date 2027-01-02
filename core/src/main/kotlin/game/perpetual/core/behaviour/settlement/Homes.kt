package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** Who sleeps in which home (spec 4.8, 4.9). People keep a home while it stands and has a bed for them. */
internal class Homes {
    /** By tile: how many sleep there. [used] has the tiles where it may be above 0; everyone takes a bed twice a day at most. */
    private var sleepers = IntArray(0)
    private var used = IntArray(0)
    private var usedCount = 0

    fun assign(s: SimState, day: Day) {
        makeRoom(s)
        val h = s.humans
        for (slot in 0 until h.count) {
            val home = h.home[slot]
            if (home < 0 || h.health[slot] <= 0) continue
            if (isHome(s, home) && belongsHere(s, day, slot, home) && sleepers[home] < bedsAt(s, home)) take(home) else h.home[slot] = -1
        }
        for (g in 0 until day.groups) {
            if ((s.tick + day.town(g).id) % SettlementRates.MOVE_HOUSE_EVERY == 0) moveToBetter(s, day, g)
            house(s, day, g)
        }
        for (i in 0 until usedCount) sleepers[used[i]] = 0
        usedCount = 0
    }

    private fun makeRoom(s: SimState) {
        if (sleepers.size != s.world.tiles) sleepers = IntArray(s.world.tiles)
        if (used.size < s.humans.count) used = IntArray(maxOf(64, 2 * s.humans.count))
    }

    /** A home is lost to those who have left the settlement that it stands in. */
    private fun belongsHere(s: SimState, day: Day, slot: Int, home: TileIndex): Boolean {
        val g = day.groupOf[slot]
        return g < 0 || distance(s.world.side, home, day.town(g).home) <= BehaviourRates.TOWN_RANGE
    }

    private fun take(home: TileIndex) {
        if (sleepers[home]++ == 0) used[usedCount++] = home
    }

    /** Gives everyone without a home a bed while there are any: grown people first, each with the small children of a mother. */
    private fun house(s: SimState, day: Day, group: Int) {
        val h = s.humans
        var best = NOT_LOOKED
        for (pass in 0..1) {
            for (i in day.memberStart[group] until day.memberStart[group + 1]) {
                val slot = day.members[i]
                if (h.home[slot] >= 0 || (pass == 0 && isSmall(s, slot))) continue
                if (best == NOT_LOOKED || (best >= 0 && sleepers[best] >= bedsAt(s, best))) best = bestFree(s, day.town(group).home)
                if (best < 0) return
                h.home[slot] = best
                take(best)
                var child = day.firstChild[slot]
                while (child >= 0) {
                    if (h.home[child] < 0 && day.groupOf[child] == group && sleepers[best] < bedsAt(s, best)) {
                        h.home[child] = best
                        take(best)
                    }
                    child = day.nextChild[child]
                }
            }
        }
    }

    /** Whoever sleeps in a poorer home than the best that has a bed free moves there. */
    private fun moveToBetter(s: SimState, day: Day, group: Int) {
        val h = s.humans
        var best = bestFree(s, day.town(group).home)
        for (i in day.memberStart[group] until day.memberStart[group + 1]) {
            if (best < 0) return
            val slot = day.members[i]
            val home = h.home[slot]
            if (home < 0 || s.world.siteType[home] >= s.world.siteType[best]) continue
            sleepers[home]--
            h.home[slot] = best
            take(best)
            if (sleepers[best] >= bedsAt(s, best)) best = bestFree(s, day.town(group).home)
        }
    }

    /** The best kind of home with a bed free near [centre], the nearest of that kind, -1 for none. */
    private fun bestFree(s: SimState, centre: TileIndex): TileIndex {
        var best = -1
        forTilesNear(s.world.side, centre, BehaviourRates.TOWN_RANGE) { t ->
            if (isHome(s, t) && sleepers[t] < bedsAt(s, t)) {
                val kind = s.world.siteType[t].toInt()
                val before = if (best < 0) 0 else s.world.siteType[best].toInt()
                val nearer = best >= 0 && distance(s.world.side, t, centre) < distance(s.world.side, best, centre)
                if (kind > before || (kind == before && nearer)) best = t
            }
        }
        return best
    }

    private fun isSmall(s: SimState, slot: Int): Boolean =
        ageDays(s, slot) < BehaviourRates.CHILD_EATS_UNTIL * Limits.DAYS_PER_YEAR && s.humans.slotOf(s.humans.mother[slot]) >= 0

    private fun bedsAt(s: SimState, tile: TileIndex): Int = BEDS[s.world.siteType[tile].toInt()]

    private companion object {
        const val NOT_LOOKED = -2

        /** By [SiteType]. */
        val BEDS = IntArray(SiteType.entries.size).also {
            it[SiteType.HUT.ordinal] = SettlementRates.BEDS_HUT
            it[SiteType.HOUSE.ordinal] = SettlementRates.BEDS_HOUSE
            it[SiteType.STONE_HOUSE.ordinal] = SettlementRates.BEDS_STONE_HOUSE
            it[SiteType.CONCRETE_HOUSE.ordinal] = SettlementRates.BEDS_CONCRETE_HOUSE
            it[SiteType.TOWER.ordinal] = SettlementRates.BEDS_TOWER
        }
    }
}
