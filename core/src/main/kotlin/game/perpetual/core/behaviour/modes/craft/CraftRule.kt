package game.perpetual.core.behaviour.craft

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * A rule of this half. [canStart] and [target] change nothing. After the first question of a day they cost about the same however
 * many people and settlements there are, and allocate nothing.
 */
internal abstract class CraftRule(protected val parts: CraftParts, protected val day: CraftDay) : ModeRule {
    override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex =
        if (canStart(s, slot, a, ctx)) place(s, slot, a, ctx) else -1

    /** Where to stand for work that can be done. */
    protected open fun place(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex = s.humans.tile[slot]

    protected fun townOf(s: SimState, slot: Int): Int = day.position(s, s.humans.settlement[slot])

    /** Whether something with [tag] can be fetched to [home] by this person. */
    protected fun isInReach(s: SimState, slot: Int, home: TileIndex, tag: ResourceTag, ctx: SimContext): Boolean =
        ctx.resources.distance(tag, home) <= parts.reachOf(s, slot)
}

/** Work for the settlement of a person, which needs one. Unless a rule says otherwise it is done at its home. */
internal abstract class TownRule(parts: CraftParts, day: CraftDay) : CraftRule(parts, day) {
    override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean {
        val town = townOf(s, slot)
        return town >= 0 && isUseful(s, slot, town, a, ctx)
    }

    /** As the general one, with the settlement looked up once. */
    override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val town = townOf(s, slot)
        return if (town >= 0 && isUseful(s, slot, town, a, ctx)) placeIn(s, slot, town, a, ctx) else -1
    }

    override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        val town = townOf(s, slot)
        if (town >= 0) work(s, slot, town, s.settlements[town], a, e, ctx)
    }

    /** Whether a day of [a] would do anything, so that nobody goes on for ever. */
    protected abstract fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean

    protected open fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex = s.settlements[town].home

    /** A day of work, which does nothing if it is of no use any more. */
    protected abstract fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext)

    protected fun has(town: Settlement, good: Good, amount: Float): Boolean = town.stock[good.ordinal] >= amount

    protected fun take(town: Settlement, good: Good, amount: Float) {
        town.stock[good.ordinal] = maxOf(0f, town.stock[good.ordinal] - amount)
    }

    protected fun give(town: Settlement, good: Good, amount: Float) {
        town.stock[good.ordinal] += amount
    }

    /** The nearest free tile of a settlement, where a site can go, -1 if it is all taken. */
    protected fun freeSpot(s: SimState, town: Int): TileIndex {
        val at = town * CraftDay.PLACE_KINDS + CraftDay.SPOT
        val kept = day.places[at]
        if (day.keeps && (kept == CraftDay.NONE || (kept >= 0 && isLand(s, kept) && isClear(s, kept)))) return kept
        return nearestTile(s.world.side, s.settlements[town].home, CraftRates.TOWN_RANGE) {
            isLand(s, it) && isClear(s, it) && !hasJob(s, it)
        }.also { day.places[at] = it }
    }

    /** Builds the workshop or school that the first work of its kind brings (spec 4.9). It takes no work of its own. */
    protected fun found(s: SimState, town: Int, kind: Int, type: SiteType, e: Float) {
        if (day.site(s, town, kind, type) >= 0) return
        var spot = freeSpot(s, town)
        if (spot >= 0 && hasJob(s, spot)) {
            day.places[town * CraftDay.PLACE_KINDS + CraftDay.SPOT] = CraftDay.UNKNOWN
            spot = freeSpot(s, town)
        }
        if (spot < 0) return
        makeSite(s, spot, type, levelOf(e))
        day.sites[town * CraftDay.SITE_KINDS + kind] = spot
    }

    /** A fifth more where the site of this work stands already. */
    protected fun bonus(s: SimState, town: Int, kind: Int, type: SiteType): Float =
        if (day.site(s, town, kind, type) >= 0) 1 + CraftRates.SITE_BONUS else 1f
}
