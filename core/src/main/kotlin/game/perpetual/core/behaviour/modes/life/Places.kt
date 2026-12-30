package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * Where near each settlement something can be built and where its sites are, looked for once a day and again only when the tile
 * found no longer holds. Sites are only made on free tiles, so a place that was not there does not come back during a day, except
 * where [freed] says so.
 */
internal class Places(private val tally: Tally) {
    private val freeKept = ArrayList<Kept>()
    private val home = register(Kept(tally, 1))
    private val sites = Kept(tally, SiteType.entries.size)

    /** Lets [kept] be forgotten when land is freed. */
    fun register(kept: Kept): Kept {
        freeKept += kept
        return kept
    }

    /** A job ended without a site, or the land changed, so there may be places that were not there. */
    fun freed() {
        for (i in 0 until freeKept.size) freeKept[i].forgetAll()
    }

    /** The free tile nearest the home of the settlement at [g] on which homes, stores and hospitals go. -1 for none. */
    fun free(s: SimState, g: Int): TileIndex = home.find(g, 0, { isFree(s, tally, it) }) {
        nearestTile(s.world.side, s.settlements[g].home, LifeModeRates.TOWN_RANGE) { isFree(s, tally, it) }
    }

    /** Whether a site of [type] stands within the town of [g]. */
    fun has(s: SimState, g: Int, type: SiteType): Boolean = sites.find(g, type.ordinal, { isSite(s, it, type) }) {
        nearestTile(s.world.side, s.settlements[g].home, LifeModeRates.TOWN_RANGE) { isSite(s, it, type) }
    } >= 0

    /** A site of [type] was made, so a settlement that had none may have one now. */
    fun made(s: SimState, type: SiteType) {
        for (g in 0 until s.settlements.size) if (sites.get(g, type.ordinal) == -1) sites.forget(g, type.ordinal)
    }
}
