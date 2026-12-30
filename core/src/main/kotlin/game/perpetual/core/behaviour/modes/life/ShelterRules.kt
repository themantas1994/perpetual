package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** BUILD_HOME: homes until everyone has a bed of the kind or better, from wood, clay or stone of the store. */
internal class BuildHomeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        jobOf(s, town, a) != null || (canBegin(s, town, kindOf(a)) && site(s, town) >= 0)

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        jobOf(s, town, a)?.tile ?: site(s, town)

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val kind = kindOf(a)
        var job = jobOf(s, town, a)
        if (job != null && !isSite(s, job.tile, SiteType.NONE)) {
            s.jobs.remove(job)
            job = null
        }
        if (job == null) {
            if (!canBegin(s, town, kind)) return
            val t = site(s, town)
            if (t < 0) return
            pay(town, materialFor(kind))
            job = start(s, town, a, t, LifeModeRates.HOME_DAYS[kind])
        }
        if (!build(s, town, job, e)) return
        makeSite(s, job.tile, HOMES[kind], levelOf(e))
        parts.handle(s, slot, job.tile)
    }

    /** From 0, the hut, to 4, the tower. */
    private fun kindOf(a: ActionDef): Int = ACTIONS.indexOf(a.id)

    private fun materialFor(kind: Int): Float = LifeModeRates.MATERIAL_PER_BED * LifeModeRates.HOME_BEDS[kind]

    /** Whether beds of this kind are short, and there is enough in store for a home of it. */
    private fun canBegin(s: SimState, town: Settlement, kind: Int): Boolean {
        var stored = 0f
        for (good in MATERIALS) stored += town.stock[good]
        if (stored < materialFor(kind)) return false
        var beds = 0
        forTiles(s.world.side, town.home, LifeModeRates.TOWN_RANGE) { t ->
            for (better in kind until HOMES.size) if (isSite(s, t, HOMES[better])) beds += LifeModeRates.HOME_BEDS[better]
        }
        return beds < tally.members(s, town.id)
    }

    private fun pay(town: Settlement, units: Float) {
        var left = units
        for (good in MATERIALS) {
            val taken = minOf(left, town.stock[good])
            town.stock[good] -= taken
            left -= taken
        }
    }

    private fun site(s: SimState, town: Settlement): TileIndex =
        nearestTile(s.world.side, town.home, LifeModeRates.TOWN_RANGE) { isFree(s, it) }

    private companion object {
        val ACTIONS = listOf("buildHut", "buildHouse", "buildStone", "pourConcrete", "buildTower")
        val HOMES = listOf(SiteType.HUT, SiteType.HOUSE, SiteType.STONE_HOUSE, SiteType.CONCRETE_HOUSE, SiteType.TOWER)

        /** Brick is baked clay, and is kept as clay. */
        val MATERIALS = intArrayOf(Good.WOOD.ordinal, Good.CLAY.ordinal, Good.STONE.ordinal)
    }
}

/** BUILD_AID: building goes faster for a day, while something is being built. */
internal class BuildAidRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.aidToday[Aid.BUILDING.ordinal] < LifeModeRates.AID_PER_E * parts.effect(s, slot, a) && building(s, town) != null

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        checkNotNull(building(s, town)).tile

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.BUILDING, LifeModeRates.AID_PER_E * e)
    }

    private fun building(s: SimState, town: Settlement): Job? = s.jobs.firstOrNull { job ->
        job.settlement == town.id && job.workLeft > 0f &&
            s.tree.actions[job.action].mode.let { it == Mode.BUILD_HOME || it == Mode.SUPPLY_WATER }
    }
}

/**
 * HABITAT: people go to live off the world for 100 days, those without a home first. At most half of a settlement is away, and
 * only while its store can feed them.
 */
internal class HabitatRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean = room(s, town) > 0

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val h = s.humans
        val going = ArrayList<Int>()
        tally.forMembers(s, town.id) { if (isHere(s, it)) going += it }
        going.sortWith(compareBy({ h.home[it] >= 0 }, { h.id[it] }))
        val count = minOf((LifeModeRates.SENT_PER_E * e).toInt(), room(s, town), going.size)
        for (i in 0 until count) h.awayUntil[going[i]] = s.tick + LifeModeRates.DAYS_AWAY
    }

    /** How many more may go. */
    private fun room(s: SimState, town: Settlement): Int {
        var away = 0
        tally.forMembers(s, town.id) { if (s.humans.awayUntil[it] > s.tick) away++ }
        val fed = town.stock[Good.FOOD.ordinal] / (LifeModeRates.AWAY_FOOD * LifeModeRates.FOOD_DAYS_AWAY)
        val most = (tally.members(s, town.id) * LifeModeRates.MOST_AWAY).toInt()
        return minOf(most, fed.toInt()) - away
    }
}

/** RESHAPE: the least fertile land within reach becomes loam. */
internal class ReshapeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        jobOf(s, town, a) != null || poorest(s, slot, town) >= 0

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        jobOf(s, town, a)?.tile ?: poorest(s, slot, town)

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        var job = jobOf(s, town, a)
        if (job != null && !isPoor(s, job.tile)) {
            s.jobs.remove(job)
            job = null
        }
        if (job == null) {
            val t = poorest(s, slot, town)
            if (t < 0) return
            job = start(s, town, a, t, LifeModeRates.RESHAPE_DAYS)
        }
        job.workLeft -= e
        if (job.workLeft > 0f) return
        s.jobs.remove(job)
        s.world.material[job.tile] = LifeModeRates.LOAM.toByte()
        s.world.mined[job.tile] = 0
        ctx.resources.rebuildNear(s, intArrayOf(job.tile))
        parts.handle(s, slot, job.tile)
    }

    private fun poorest(s: SimState, slot: Int, town: Settlement): TileIndex {
        val side = s.world.side
        var best = -1
        var least = 0f
        forTiles(side, town.home, range(s, slot, LifeModeRates.RESHAPE_RANGE)) { t ->
            if (isFree(s, t) && isPoor(s, t)) {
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
