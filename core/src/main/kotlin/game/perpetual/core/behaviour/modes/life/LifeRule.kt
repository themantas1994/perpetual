package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/** What the rules ask of a person's reach. */
internal abstract class ReachingRule(protected val parts: LifeParts, protected val tally: Tally) : ModeRule {
    /** How far this person fetches from, at most [most] tiles. */
    protected fun range(s: SimState, slot: Int, most: Int = LifeModeRates.FETCH_RANGE): Int = minOf(parts.reachOf(s, slot), most)

    protected fun variant(a: ActionDef): Int = tally.tree.variant[a.index]
}

/**
 * Work for the settlement of a person, which needs one. Unless a rule says otherwise it is done at its home. `g` is the position of
 * the settlement in `SimState.settlements`.
 */
internal abstract class LifeRule(parts: LifeParts, tally: Tally) : ReachingRule(parts, tally) {
    final override fun canStart(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = target(s, slot, a, ctx) >= 0

    final override fun target(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): TileIndex {
        tally.begin(s)
        val g = tally.townOf(s, slot)
        return if (g < 0) -1 else find(s, slot, g, s.settlements[g], a, ctx)
    }

    final override fun work(s: SimState, slot: Int, a: ActionDef, e: Float, ctx: SimContext) {
        tally.begin(s)
        val g = tally.townOf(s, slot)
        if (g >= 0) work(s, slot, g, s.settlements[g], a, e, ctx)
    }

    final override fun food(s: SimState, slot: Int, a: ActionDef, e: Float, later: Boolean, ctx: SimContext): Float {
        tally.begin(s)
        val g = tally.townOf(s, slot)
        return if (g < 0) 0f else foodOf(s, slot, g, s.settlements[g], a, e, later, ctx)
    }

    /** As [ModeRule.food], for a member of a settlement. */
    protected open fun foodOf(
        s: SimState,
        slot: Int,
        g: Int,
        town: Settlement,
        a: ActionDef,
        e: Float,
        later: Boolean,
        ctx: SimContext,
    ): Float = 0f

    /**
     * Where to stand for a day of [a], -1 if it would do nothing, so that nobody goes on for ever. It is asked very often: it costs
     * the same however many live there, after the first question of the day.
     */
    protected open fun find(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): TileIndex =
        if (isUseful(s, slot, g, town, a, ctx)) town.home else -1

    /** For the work done at home, whether a day of [a] would do anything. */
    protected open fun isUseful(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, ctx: SimContext): Boolean = false

    protected abstract fun work(s: SimState, slot: Int, g: Int, town: Settlement, a: ActionDef, e: Float, ctx: SimContext)

    /** Whether [help] for one day, gathered today, already covers all who live in the settlement. */
    protected fun covers(s: SimState, g: Int, town: Settlement, help: Aid): Boolean = town.aidToday[help.ordinal] >= tally.members(s, g)
}

internal fun tilesBetween(side: Int, a: TileIndex, b: TileIndex): Int = maxOf(abs(a % side - b % side), abs(a / side - b / side))

private fun abs(x: Int): Int = if (x < 0) -x else x

/** Calls [with] for each tile at most [range] from [centre], in rows from the top. */
internal inline fun forTiles(side: Int, centre: TileIndex, range: Int, with: (TileIndex) -> Unit) {
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
        for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) with(ny * side + nx)
    }
}

/** The nearest tile to [centre] that [fits], from [least] to [most] tiles away, the first in rows of equals. -1 for none. */
internal inline fun nearestTile(side: Int, centre: TileIndex, most: Int, least: Int = 0, fits: (TileIndex) -> Boolean): TileIndex {
    val x = centre % side
    val y = centre / side
    for (ring in least..most) {
        for (ny in maxOf(0, y - ring)..minOf(side - 1, y + ring)) {
            // Only the two ends of the rows between the top and the bottom are on the ring
            val step = if (ny == y - ring || ny == y + ring) 1 else maxOf(1, 2 * ring)
            var nx = x - ring
            while (nx <= x + ring) {
                if (nx in 0 until side && fits(ny * side + nx)) return ny * side + nx
                nx += step
            }
        }
    }
    return -1
}

/** Alive and not off the world. */
internal fun isHere(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0f && s.humans.awayUntil[slot] <= s.tick

/** Whether the person knows the node, false for the node -1 that the tree does not have. */
internal fun knows(s: SimState, slot: Int, node: Int): Boolean =
    node >= 0 && s.humans.known[slot * KNOWN_WORDS + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

internal fun yearsOf(s: SimState, slot: Int): Int = (s.tick - s.humans.bornTick[slot]) / Limits.DAYS_PER_YEAR

internal fun isLand(s: SimState, t: TileIndex): Boolean = s.world.water[t].toInt() == 0

/** Land with nothing on it, where something can be built. */
internal fun isFree(s: SimState, tally: Tally, t: TileIndex): Boolean = isLand(s, t) &&
    s.world.siteType[t].toInt() == SiteType.NONE.ordinal &&
    s.world.fireDays[t].toInt() == 0 &&
    s.world.floodDays[t].toInt() == 0 &&
    !tally.jobs.isOn(t)

internal fun isSite(s: SimState, t: TileIndex, type: SiteType): Boolean = s.world.siteType[t].toInt() == type.ordinal

/** The level of a site that work of effect [e] makes (spec 4.9). */
internal fun levelOf(e: Float): Int = StrictMath.round(e).coerceIn(0, 10)

internal fun makeSite(s: SimState, t: TileIndex, type: SiteType, level: Int) {
    s.world.siteType[t] = type.ordinal.toByte()
    s.world.siteLevel[t] = level.toByte()
    s.world.siteCondition[t] = 100
    s.world.tended[t] = 0
}

/** Longs of `Humans.known` for each person. */
internal const val KNOWN_WORDS = 6
