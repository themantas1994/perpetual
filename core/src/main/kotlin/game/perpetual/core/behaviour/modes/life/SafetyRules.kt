package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.TileIndex

/**
 * ARM: whoever has the materials of their weapon in store may take it up. The fight power of `1 + E` is counted where people are
 * attacked, so the work itself only practises.
 */
internal class ArmRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        s.tree.nodes[a.givenBy].needs.all { group -> isStored(town, group) }

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex = s.humans.tile[slot]

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) = Unit

    /** Whether the store holds one of the things of this group of tags, or none of them is a thing that can be stored. */
    private fun isStored(town: Settlement, group: Int): Boolean {
        var storable = false
        for ((tag, good) in GOODS) {
            if (group and (1 shl tag.ordinal) == 0) continue
            if (town.stock[good.ordinal] >= 1f) return true
            storable = true
        }
        return !storable
    }

    private companion object {
        val GOODS = listOf(
            ResourceTag.STONE to Good.STONE,
            ResourceTag.SHARP_STONE to Good.STONE,
            ResourceTag.WOOD to Good.WOOD,
            ResourceTag.FIBRE to Good.FIBRE,
            ResourceTag.ANIMAL to Good.HIDE,
            ResourceTag.COPPER to Good.COPPER,
            ResourceTag.TIN to Good.TIN,
            ResourceTag.LEAD to Good.LEAD,
            ResourceTag.IRON to Good.IRON,
            ResourceTag.SULFUR to Good.SULFUR,
            ResourceTag.SALTPETRE to Good.SALTPETRE,
        )
    }
}

/**
 * GUARD: the day's best guard holds off animals and raids. `fortify` makes the wall that does so from then on, or makes it
 * higher. A guard is of no use behind a wall that is as good.
 */
internal class GuardRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean {
        val e = parts.effect(s, slot, a)
        val wall = wall(s, town)
        val level = if (wall < 0) 0 else s.world.siteLevel[wall].toInt()
        if (a.id == FORTIFY) return !tally.isDone(s, town.id, a.index) && levelOf(e) > level && place(s, slot, town, a, ctx) >= 0
        return e > level && town.aidToday[Aid.GUARD.ordinal] < e
    }

    override fun place(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        if (a.id != FORTIFY) return town.home
        val wall = wall(s, town)
        return if (wall >= 0) wall else site(s, town)
    }

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.GUARD, e)
        if (a.id != FORTIFY) return
        tally.setDone(s, town.id, a.index)
        val wall = wall(s, town)
        if (wall >= 0 && levelOf(e) <= s.world.siteLevel[wall]) return
        val t = if (wall >= 0) wall else site(s, town)
        if (t < 0) return
        makeSite(s, t, SiteType.WALL, levelOf(e))
        parts.handle(s, slot, t)
    }

    /** The highest wall near home, -1 for none. */
    private fun wall(s: SimState, town: Settlement): TileIndex {
        var best = -1
        forTiles(s.world.side, town.home, LifeModeRates.WALL_RANGE) {
            if (isSite(s, it, SiteType.WALL) && (best < 0 || s.world.siteLevel[it] > s.world.siteLevel[best])) best = it
        }
        return best
    }

    private fun site(s: SimState, town: Settlement): TileIndex =
        nearestTile(s.world.side, town.home, LifeModeRates.WALL_RANGE, 1) { isFree(s, it) }

    private companion object {
        const val FORTIFY = "fortify"
    }
}

/** ORDER: order rises by E, up to 100. */
internal class OrderRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.order < LifeModeRates.MOST_ORDER

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.order = minOf(LifeModeRates.MOST_ORDER, town.order + e)
    }
}

/**
 * FORESEE: the settlement is warned for 30 days, which halves what drought and flood take. `keepSeasons` also adds to the
 * harvest, and `steerWeather` ends a drought or a storm, or brings rain to a dry home. One person a day does each.
 */
internal class ForeseeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !tally.isDone(s, town.id, a.index)

    override fun work(s: SimState, slot: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        tally.setDone(s, town.id, a.index)
        town.raise(Aid.WARNING, 1f)
        when (a.id) {
            "keepSeasons" -> town.raise(Aid.SEASONS, LifeModeRates.HARVEST_KNOWN_GAIN)
            "steerWeather" -> steer(s, slot, town)
        }
    }

    private fun steer(s: SimState, slot: Int, town: Settlement) {
        val world = s.world
        if (world.droughtDaysLeft > 0) {
            world.droughtDaysLeft = 0
            return
        }
        val reach = parts.reachOf(s, slot)
        if (world.storms.removeAll { tilesBetween(world.side, town.home, it.tile) <= reach + it.radius }) return
        if (world.moisture[town.home] < LifeModeRates.DRY_HOME) world.storms += Storm(town.home, LifeModeRates.STORM_RADIUS, 1)
    }
}
