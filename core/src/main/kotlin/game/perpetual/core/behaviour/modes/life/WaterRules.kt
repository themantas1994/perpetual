package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * SUPPLY_WATER: `digWell` and `pump` dig a well, `channelWater` and `desalt` lay a channel a tile at a time from water towards
 * home. Each serves 200 x its level people, and none is wanted beside natural fresh water.
 */
internal class SupplyWaterRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        jobOf(s, town, a) != null || (isShort(s, town) && site(s, town, a) >= 0)

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        jobOf(s, town, a)?.tile ?: site(s, town, a)

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val well = isWell(a)
        var job = jobOf(s, town, a)
        if (job != null && !isSite(s, job.tile, SiteType.NONE)) {
            s.jobs.remove(job)
            job = null
        }
        if (job == null) {
            if (!isShort(s, town)) return
            val t = site(s, town, a)
            if (t < 0) return
            job = start(s, town, a, t, if (well) LifeModeRates.WELL_DAYS else LifeModeRates.CHANNEL_DAYS)
        }
        if (!build(s, town, job, e)) return
        makeSite(s, job.tile, if (well) SiteType.WELL else SiteType.CHANNEL, levelOf(e))
        ctx.resources.rebuildNear(s, intArrayOf(job.tile))
        parts.handle(s, slot, job.tile)
    }

    private fun isWell(a: ActionDef): Boolean = a.id == "digWell" || a.id == "pump"

    /** Whether the settlement has neither water at hand nor wells and channels enough. */
    private fun isShort(s: SimState, town: Settlement): Boolean {
        var served = 0
        forTiles(s.world.side, town.home, LifeModeRates.DRINK_RANGE) { t ->
            if (isFresh(s, t)) return false
            if (isSite(s, t, SiteType.WELL) || isSite(s, t, SiteType.CHANNEL)) {
                // A site of level 0 still counts as one, or the weakest diggers would never be done
                served += LifeModeRates.PEOPLE_PER_WATER_LEVEL * maxOf(1, s.world.siteLevel[t].toInt())
            }
        }
        return served < tally.members(s, town.id)
    }

    private fun site(s: SimState, town: Settlement, a: ActionDef): TileIndex {
        val side = s.world.side
        if (isWell(a)) {
            return nearestTile(side, town.home, LifeModeRates.DRINK_RANGE) { t ->
                isFree(s, t) && (
                    s.world.moisture[t] >= LifeModeRates.WELL_MOISTURE ||
                        nearestTile(side, t, LifeModeRates.DRINK_RANGE) { !isLand(s, it) } >= 0
                    )
            }
        }
        val salt = a.id == "desalt"
        return nearestTile(side, town.home, LifeModeRates.FETCH_RANGE) { t ->
            isFree(s, t) && nearestTile(side, t, 1, 1) {
                isSite(s, it, SiteType.CHANNEL) || isFresh(s, it) || (salt && !isLand(s, it))
            } >= 0
        }
    }

    private fun isFresh(s: SimState, t: TileIndex): Boolean {
        val water = s.world.water[t].toInt() and 0xFF
        if (water == 0) return false
        val body = checkNotNull(s.world.body(water)) { "no water body $water" }
        return body.salt <= LifeModeRates.FRESH_SALT && body.poison <= LifeModeRates.FRESH_POISON
    }
}

/** CLEAN_WATER: for a day the water of 100 x E people does less harm. */
internal class CleanWaterRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean = !covers(s, town, Aid.CLEANED)

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.CLEANED, LifeModeRates.CLEANED_PER_E * e)
        town.raise(Aid.CLEANING, e)
    }
}
