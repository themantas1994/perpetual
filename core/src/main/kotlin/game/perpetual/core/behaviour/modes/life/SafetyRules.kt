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
    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        for (group in s.tree.nodes[a.givenBy].needs) if (!isStored(town, group)) return -1
        return s.humans.tile[slot]
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) = Unit

    /** Whether the store holds one of the things of this group of tags, or none of them is a thing that can be stored. */
    private fun isStored(town: Settlement, group: Int): Boolean {
        var storable = false
        for (i in TAGS.indices) {
            if (group and (1 shl TAGS[i].ordinal) == 0) continue
            if (town.stock[GOODS[i].ordinal] >= 1f) return true
            storable = true
        }
        return !storable
    }

    private companion object {
        val TAGS = arrayOf(
            ResourceTag.STONE, ResourceTag.SHARP_STONE, ResourceTag.WOOD, ResourceTag.FIBRE, ResourceTag.ANIMAL, ResourceTag.COPPER,
            ResourceTag.TIN, ResourceTag.LEAD, ResourceTag.IRON, ResourceTag.SULFUR, ResourceTag.SALTPETRE,
        )
        val GOODS = arrayOf(
            Good.STONE, Good.STONE, Good.WOOD, Good.FIBRE, Good.HIDE, Good.COPPER, Good.TIN, Good.LEAD, Good.IRON, Good.SULFUR,
            Good.SALTPETRE,
        )
    }
}

/**
 * GUARD: the day's best guard holds off animals and raids. `fortify` makes the wall that does so from then on, or makes it
 * higher. A guard is of no use behind a wall that is as good.
 */
internal class GuardRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    /** By settlement, the highest wall near home, and where one would go. */
    private val walls = Kept(tally, 1)
    private val places = tally.places.register(Kept(tally, 1))

    override fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex {
        val e = parts.effect(s, slot, a)
        val wall = wall(s, g, town)
        val level = if (wall < 0) 0 else s.world.siteLevel[wall].toInt()
        if (variant(a) != Variant.FORTIFY) return if (e > level && town.aidToday[Aid.GUARD.ordinal] < e) town.home else -1
        return when {
            tally.isDone(s, g, a.index) || levelOf(e) <= level -> -1
            wall >= 0 -> wall
            else -> place(s, g, town)
        }
    }

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.raise(Aid.GUARD, e)
        if (variant(a) != Variant.FORTIFY) return
        tally.setDone(s, g, a.index)
        val wall = wall(s, g, town)
        if (wall >= 0 && levelOf(e) <= s.world.siteLevel[wall]) return
        val t = if (wall >= 0) wall else place(s, g, town)
        if (t < 0) return
        makeSite(s, t, SiteType.WALL, levelOf(e))
        for (i in 0 until s.settlements.size) {
            if (tilesBetween(s.world.side, s.settlements[i].home, t) <= LifeModeRates.WALL_RANGE) walls.forget(i)
        }
        parts.handle(s, slot, t)
    }

    /** The highest wall near home, -1 for none. */
    private fun wall(s: SimState, g: Int, town: Settlement): TileIndex = walls.find(g, 0, { isSite(s, it, SiteType.WALL) }) {
        var best = -1
        forTiles(s.world.side, town.home, LifeModeRates.WALL_RANGE) {
            if (isSite(s, it, SiteType.WALL) && (best < 0 || s.world.siteLevel[it] > s.world.siteLevel[best])) best = it
        }
        best
    }

    private fun place(s: SimState, g: Int, town: Settlement): TileIndex = places.find(g, 0, { isFree(s, tally, it) }) {
        nearestTile(s.world.side, town.home, LifeModeRates.WALL_RANGE, 1) { isFree(s, tally, it) }
    }
}

/** ORDER: order rises by E, up to 100. */
internal class OrderRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        town.order < LifeModeRates.MOST_ORDER

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        town.order = minOf(LifeModeRates.MOST_ORDER, town.order + e)
    }
}

/**
 * FORESEE: the settlement is warned for 30 days, which halves what drought and flood take. `keepSeasons` also adds to the
 * harvest, and `steerWeather` ends a drought or a storm, or brings rain to a dry home. One person a day does each.
 */
internal class ForeseeRule(parts: LifeParts, tally: Tally) : LifeRule(parts, tally) {
    override fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean =
        !tally.isDone(s, g, a.index)

    override fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        tally.setDone(s, g, a.index)
        town.raise(Aid.WARNING, 1f)
        when (variant(a)) {
            Variant.KEEP_SEASONS -> town.raise(Aid.SEASONS, LifeModeRates.HARVEST_KNOWN_GAIN)
            Variant.STEER -> steer(s, slot, town)
        }
    }

    private fun steer(s: SimState, slot: Int, town: Settlement) {
        val world = s.world
        if (world.droughtDaysLeft > 0) {
            world.droughtDaysLeft = 0
            return
        }
        val reach = parts.reachOf(s, slot)
        var ended = false
        for (i in world.storms.size - 1 downTo 0) {
            val storm = world.storms[i]
            if (tilesBetween(world.side, town.home, storm.tile) <= reach + storm.radius) {
                world.storms.removeAt(i)
                ended = true
            }
        }
        if (!ended && world.moisture[town.home] < LifeModeRates.DRY_HOME) {
            world.storms += Storm(town.home, LifeModeRates.STORM_RADIUS, 1)
        }
    }
}
