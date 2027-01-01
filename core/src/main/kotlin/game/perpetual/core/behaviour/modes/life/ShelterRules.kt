package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** BUILD_HOME: homes until everyone has a bed of the kind or better, from wood, clay or stone of the store. */
internal class BuildHomeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, how many homes of each kind stand in it. */
    private val homes = Kept(tally, HOMES.size)

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val job = tally.jobs.of(s, g, a)
        return when {
            job != null -> job.tile
            canBegin(s, g, town, kindOf(a)) -> tally.places.free(s, g)
            else -> -1
        }
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val kind = kindOf(a)
        var job = tally.jobs.of(s, g, a)
        if (job != null && !isSite(s, job.tile, SiteType.NONE)) {
            tally.jobs.end(s, job, tally)
            job = null
        }
        if (job == null) {
            if (!canBegin(s, g, town, kind)) return
            val t = tally.places.free(s, g)
            if (t < 0) return
            pay(town, materialFor(kind))
            job = tally.jobs.start(s, town, a, t, LifeModeRates.HOME_DAYS[kind], tally)
        }
        if (!tally.jobs.build(s, town, job, e, tally)) return
        makeSite(s, job.tile, HOMES[kind], levelOf(e))
        note(s, job.tile, kind)
        parts.handle(s, slot, job.tile)
    }

    /** From 0, the hut, to 4, the tower. */
    private fun kindOf(a: ActionDef): Int = variant(a) - 1

    private fun materialFor(kind: Int): Float = LifeModeRates.MATERIAL_PER_BED * LifeModeRates.HOME_BEDS[kind]

    /** Whether beds of this kind are short, and there is enough in store for a home of it. */
    private fun canBegin(s: SimState, g: Int, town: Settlement, kind: Int): Boolean {
        var stored = 0f
        for (good in MATERIALS) stored += town.stock[good]
        if (stored < materialFor(kind)) return false
        if (homes.get(g, 0) == UNKNOWN) count(s, g, town)
        var beds = 0
        for (better in kind until HOMES.size) beds += homes.get(g, better) * LifeModeRates.HOME_BEDS[better]
        return beds < tally.members(s, g)
    }

    private fun count(s: SimState, g: Int, town: Settlement) {
        for (kind in HOMES.indices) homes.put(g, kind, 0)
        forTiles(s.world.side, town.home, LifeModeRates.TOWN_RANGE) { t ->
            val site = s.world.siteType[t].toInt()
            // The homes are the site types from the hut on, one after another
            val kind = site - SiteType.HUT.ordinal
            if (kind >= 0 && kind < HOMES.size) homes.put(g, kind, homes.get(g, kind) + 1)
        }
    }

    /** A home of this kind stands at [t] now. */
    private fun note(s: SimState, t: TileIndex, kind: Int) {
        for (g in 0 until s.settlements.size) {
            val count = homes.get(g, kind)
            if (count != UNKNOWN && tilesBetween(s.world.side, s.settlements[g].home, t) <= LifeModeRates.TOWN_RANGE) {
                homes.put(g, kind, count + 1)
            }
        }
    }

    private fun pay(town: Settlement, units: Float) {
        var left = units
        for (good in MATERIALS) {
            val taken = minOf(left, town.stock[good])
            town.stock[good] -= taken
            left -= taken
        }
    }

    private companion object {
        val HOMES = arrayOf(SiteType.HUT, SiteType.HOUSE, SiteType.STONE_HOUSE, SiteType.CONCRETE_HOUSE, SiteType.TOWER)

        /** Brick is baked clay, and is kept as clay. */
        val MATERIALS = intArrayOf(Good.WOOD.ordinal, Good.CLAY.ordinal, Good.STONE.ordinal)
    }
}

/** BUILD_AID: building goes faster for a day, while something is being built. */
internal class BuildAidRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val job = tally.jobs.building(s, g)
        if (job == null || town.aidToday[Aid.BUILDING.ordinal] >= LifeModeRates.AID_PER_E * parts.effect(s, slot, a)) return -1
        return job.tile
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.BUILDING, LifeModeRates.AID_PER_E * e)
    }
}

/**
 * HABITAT: people go to live off the world for 100 days, those without a home first. At most half of a settlement is away, and
 * only while its store can feed them.
 */
internal class HabitatRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, how many are off the world. */
    private val away = Kept(tally, 1)

    /** By settlement, those who are here in the order they would go. */
    private val going = TownList(tally)

    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean = room(s, g, town) > 0

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val count = minOf((LifeModeRates.SENT_PER_E * e).toInt(), room(s, g, town))
        if (count <= 0) return
        going.build(s, g) {
            if (isHere(s, it)) keyOf(if (h.home[it] >= 0) 1 else 0, h.id[it]) else TownList.LEAVE_OUT
        }
        var front = going.front(g)
        var sent = 0
        while (sent < count && front < going.size(g)) {
            val member = going.slot(s, g, front++)
            if (member >= 0 && isHere(s, member)) {
                h.awayUntil[member] = s.tick + LifeModeRates.DAYS_AWAY
                sent++
            }
        }
        going.passOver(g, front)
        if (sent == 0) return
        away.put(g, 0, away.get(g) + sent)
        tally.gone(g)
    }

    /** How many more may go. */
    private fun room(s: SimState, g: Int, town: Settlement): Int {
        var gone = away.get(g)
        if (gone == UNKNOWN) {
            var count = 0
            tally.forMembers(s, g) { if (s.humans.awayUntil[it] > s.tick) count++ }
            away.put(g, 0, count)
            gone = count
        }
        val fed = town.stock[Good.FOOD.ordinal] / (LifeModeRates.AWAY_FOOD * LifeModeRates.FOOD_DAYS_AWAY)
        val most = (tally.members(s, g) * LifeModeRates.MOST_AWAY).toInt()
        return minOf(most, fed.toInt()) - gone
    }
}

/** RESHAPE: the least fertile land within reach becomes loam. */
internal class ReshapeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement and range, the land to reshape next. */
    private val poorest = tally.places.register(Kept(tally, Tally.RANGE_SLOTS))

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        tally.jobs.of(s, g, a)?.tile ?: poorest(s, slot, g, town)

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        var job = tally.jobs.of(s, g, a)
        if (job != null && !isPoor(s, job.tile)) {
            tally.jobs.end(s, job, tally)
            tally.places.freed()
            job = null
        }
        if (job == null) {
            val t = poorest(s, slot, g, town)
            if (t < 0) return
            job = tally.jobs.start(s, town, a, t, LifeModeRates.RESHAPE_DAYS, tally)
        }
        job.workLeft -= e
        if (job.workLeft > 0f) return
        tally.jobs.end(s, job, tally)
        s.world.material[job.tile] = LifeModeRates.LOAM.toByte()
        s.world.mined[job.tile] = 0
        tally.places.freed()
        ctx.resources.rebuildNear(s, intArrayOf(job.tile))
        parts.handle(s, slot, job.tile)
    }

    private fun poorest(s: SimState, slot: Int, g: Int, town: Settlement): TileIndex {
        val range = range(s, slot, LifeModeRates.RESHAPE_RANGE)
        return poorest.find(g, tally.rangeSlot(range), { isFree(s, tally, it) && isPoor(s, it) }) { look(s, town, range) }
    }

    private fun look(s: SimState, town: Settlement, range: Int): TileIndex {
        val side = s.world.side
        var best = -1
        var least = 0f
        forTiles(side, town.home, range) { t ->
            if (isFree(s, tally, t) && isPoor(s, t)) {
                val fertility = fertility(s, t)
                val nearer = best >= 0 && tilesBetween(side, town.home, t) < tilesBetween(side, town.home, best)
                if (best < 0 || fertility < least || (fertility == least && nearer)) {
                    best = t
                    least = fertility
                }
            }
        }
        return best
    }

    private fun isPoor(s: SimState, t: TileIndex): Boolean =
        isLand(s, t) && isSite(s, t, SiteType.NONE) && fertility(s, t) < s.world.materials[LifeModeRates.LOAM].fertility

    private fun fertility(s: SimState, t: TileIndex): Float = s.world.materials[s.world.material[t].toInt() and 0xFF].fertility
}
