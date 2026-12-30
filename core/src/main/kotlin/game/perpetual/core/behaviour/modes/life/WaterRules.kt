package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates

/**
 * SUPPLY_WATER: `digWell` and `pump` dig wells, `channelWater` and `desalt` lay a channel a tile at a time from water towards
 * home. Each serves 200 x its level people, whatever water nature gives, and each of the two kinds is wanted until it serves
 * everyone. Where it does, or there is no place for more, one a day of each action keeps the nearest one up.
 */
internal class SupplyWaterRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement: the people that the wells and the channels near home serve, and the nearest of each, -1 for none. */
    private val works = Kept(tally, SURVEY)

    /** By settlement and action: where the next well or channel goes, -1 for nowhere. */
    private val places = tally.places.register(Kept(tally, KINDS))

    /** By settlement, 1 with salt water within [LifeModeRates.FETCH_RANGE] of home. */
    private val salty = Kept(tally, 1)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val job = tally.jobs.of(s, g, a)
        if (job != null) return job.tile
        if (isShort(s, g, town, a)) {
            val t = site(s, g, town, a)
            if (t >= 0) return t
        }
        return toKeep(s, g, town, a)
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val well = isWell(a)
        var job = tally.jobs.of(s, g, a)
        if (job != null && !isSite(s, job.tile, SiteType.NONE)) {
            tally.jobs.end(s, job, tally)
            job = null
        }
        if (job == null) {
            val t = if (isShort(s, g, town, a)) site(s, g, town, a) else -1
            if (t < 0) {
                keep(s, g, town, a, e)
                return
            }
            job = tally.jobs.start(s, town, a, t, if (well) LifeModeRates.WELL_DAYS else LifeModeRates.CHANNEL_DAYS, tally)
        }
        if (!tally.jobs.build(s, town, job, e, tally)) return
        makeSite(s, job.tile, if (well) SiteType.WELL else SiteType.CHANNEL, levelOf(e))
        changed(s, job.tile)
        ctx.resources.rebuildNear(s, intArrayOf(job.tile))
        parts.handle(s, slot, job.tile)
    }

    private fun isWell(a: ActionDef): Boolean = variant(a) == Variant.WELL

    /** The site that a day of [a] would keep up, -1 for none. */
    private fun toKeep(s: SimState, g: Int, town: Settlement, a: ActionDef): TileIndex {
        if (tally.isDone(s, g, a.index)) return -1
        if (variant(a) == Variant.DESALT && !hasSalt(s, g, town)) return -1
        survey(s, g, town)
        return works.get(g, if (isWell(a)) NEAR_WELL else NEAR_CHANNEL)
    }

    /** A day's upkeep: it costs nothing, makes no site and never lowers a level. */
    private fun keep(s: SimState, g: Int, town: Settlement, a: ActionDef, e: Float) {
        val t = toKeep(s, g, town, a)
        if (t < 0) return
        tally.setDone(s, g, a.index)
        s.world.siteCondition[t] = 100
        val before = s.world.siteLevel[t].toInt()
        val level = maxOf(before, levelOf(e))
        s.world.siteLevel[t] = level.toByte()
        // Only what it serves changes, and only if the level did
        val more = served(level) - served(before)
        if (more == 0) return
        val kind = if (isWell(a)) WELLS else CHANNELS
        for (i in 0 until s.settlements.size) {
            val count = works.get(i, kind)
            if (count != UNKNOWN && tilesBetween(s.world.side, s.settlements[i].home, t) <= LifeModeRates.DRINK_RANGE) {
                works.put(i, kind, count + more)
            }
        }
    }

    /** A site of level 0 still counts as one, or the weakest diggers would never be done. */
    private fun served(level: Int): Int = LifeModeRates.PEOPLE_PER_WATER_LEVEL * maxOf(1, level)

    /** Whether the sites of the kind that [a] builds do not serve all who live there. */
    private fun isShort(s: SimState, g: Int, town: Settlement, a: ActionDef): Boolean {
        survey(s, g, town)
        return works.get(g, if (isWell(a)) WELLS else CHANNELS) < tally.members(s, g)
    }

    private fun survey(s: SimState, g: Int, town: Settlement) {
        if (works.get(g, WELLS) != UNKNOWN) return
        val side = s.world.side
        var wells = 0
        var channels = 0
        var well = -1
        var channel = -1
        forTiles(side, town.home, LifeModeRates.DRINK_RANGE) { t ->
            val serves = served(s.world.siteLevel[t].toInt())
            if (isSite(s, t, SiteType.WELL) && isWet(s, t)) {
                wells += serves
                if (well < 0 || tilesBetween(side, town.home, t) < tilesBetween(side, town.home, well)) well = t
            } else if (isSite(s, t, SiteType.CHANNEL)) {
                channels += serves
                if (channel < 0 || tilesBetween(side, town.home, t) < tilesBetween(side, town.home, channel)) channel = t
            }
        }
        works.put(g, WELLS, wells)
        works.put(g, CHANNELS, channels)
        works.put(g, NEAR_WELL, well)
        works.put(g, NEAR_CHANNEL, channel)
    }

    /** Whether a well here would give water (spec 2.13). */
    private fun isWet(s: SimState, t: TileIndex): Boolean = s.world.moisture[t] >= WorldRates.WELL_MOISTURE

    /** A well or channel new at [t] changes what the towns near it have and where they can build. */
    private fun changed(s: SimState, t: TileIndex) {
        for (g in 0 until s.settlements.size) {
            if (tilesBetween(s.world.side, s.settlements[g].home, t) <= LifeModeRates.FETCH_RANGE + 1) {
                works.forget(g)
                places.forget(g)
            }
        }
    }

    private fun site(s: SimState, g: Int, town: Settlement, a: ActionDef): TileIndex {
        val kind = variant(a) - Variant.WELL
        return places.find(g, kind, { isFree(s, tally, it) }) { look(s, town, a) }
    }

    private fun look(s: SimState, town: Settlement, a: ActionDef): TileIndex {
        val side = s.world.side
        if (isWell(a)) {
            return nearestTile(side, town.home, LifeModeRates.DRINK_RANGE) { t ->
                isFree(s, tally, t) && isWet(s, t) && (
                    s.world.moisture[t] >= LifeModeRates.WELL_MOISTURE ||
                        nearestTile(side, t, LifeModeRates.DRINK_RANGE) { !isLand(s, it) } >= 0
                    )
            }
        }
        val salt = variant(a) == Variant.DESALT
        return nearestTile(side, town.home, LifeModeRates.FETCH_RANGE) { t ->
            isFree(s, tally, t) && nearestTile(side, t, 1, 1) {
                isSite(s, it, SiteType.CHANNEL) || isFresh(s, it) || (salt && !isLand(s, it))
            } >= 0
        }
    }

    private fun hasSalt(s: SimState, g: Int, town: Settlement): Boolean {
        var found = salty.get(g)
        if (found == UNKNOWN) {
            val water = nearestTile(s.world.side, town.home, LifeModeRates.FETCH_RANGE) {
                val id = s.world.water[it].toInt() and 0xFF
                id != 0 && checkNotNull(s.world.body(id)) { "no water body $id" }.salt >= WorldRates.SALT_WATER
            }
            found = if (water >= 0) 1 else 0
            salty.put(g, 0, found)
        }
        return found == 1
    }

    private fun isFresh(s: SimState, t: TileIndex): Boolean {
        val water = s.world.water[t].toInt() and 0xFF
        if (water == 0) return false
        val body = checkNotNull(s.world.body(water)) { "no water body $water" }
        return body.salt <= LifeModeRates.FRESH_SALT && body.poison <= LifeModeRates.FRESH_POISON
    }

    private companion object {
        const val WELLS = 0
        const val CHANNELS = 1
        const val NEAR_WELL = 2
        const val NEAR_CHANNEL = 3
        const val SURVEY = 4

        /** Well, channel and desalt, in the order of their variants. */
        const val KINDS = 3
    }
}

/** CLEAN_WATER: for a day the water of 100 x E people does less harm. */
internal class CleanWaterRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !covers(s, g, town, Aid.CLEANED)

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.CLEANED, LifeModeRates.CLEANED_PER_E * e)
        town.raise(Aid.CLEANING, e)
    }
}
