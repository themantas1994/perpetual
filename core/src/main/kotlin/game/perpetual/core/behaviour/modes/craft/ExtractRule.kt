package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/**
 * Digging and mining bring up the good that the store has least of. Only minerals raise `mined`: it says how much of a tile's
 * deposits is gone. Once the store holds enough of all, one a day goes on with each action. Accidents are rolled by the lifecycle.
 */
internal class ExtractRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    /** Whether [goodFor] would find one, without picking it. */
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean {
        var goods = day.facts.digs[a.index] and day.goodsWithin(s, town, parts.reachOf(s, slot))
        if (goods == 0) return false
        if (!day.isDone(town, a.index)) return true
        val stock = s.settlements[town].stock
        val enough = CraftRates.KEEP * day.members(s, town)
        while (goods != 0) {
            if (stock[goods.countTrailingZeroBits()] < enough) return true
            goods = goods and (goods - 1)
        }
        return false
    }

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val home = s.settlements[town].home
        val reach = parts.reachOf(s, slot)
        val good = goodFor(s, town, a, reach)
        val t = if (good < 0) -1 else day.source(s, town, good, reach)
        return if (t >= 0 && tilesBetween(s.world.side, home, t) <= CraftRates.WALK_TO_DIG) t else home
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val reach = parts.reachOf(s, slot)
        val good = goodFor(s, town, a, reach)
        if (good < 0) return
        val t = day.source(s, town, good, reach)
        if (t < 0) return
        val material = s.world.materials[s.world.material[t].toInt() and 0xFF]
        var units = CraftRates.UNITS_PER_E * e * 2 / (1 + material.hardness / 2)
        if (good >= Good.COPPER.ordinal) {
            val richness = material.deposits[good - Good.COPPER.ordinal]
            val mined = s.world.mined[t].toInt()
            units = minOf(units, (FULL - mined) * richness / CraftRates.MINED_PER_UNIT)
            val raised = byChance(ctx.rng(Stream.BEHAVIOUR), units * CraftRates.MINED_PER_UNIT / richness)
            s.world.mined[t] = minOf(FULL, mined + raised).toByte()
            if (s.world.mined[t] >= FULL) day.emptied(t)
        }
        home.stock[good] += units
        parts.handle(s, slot, t)
        day.setDone(town, a.index)
    }

    /** The good to bring up, -1 for none. */
    private fun goodFor(s: SimState, town: Int, a: ActionDef, reach: Int): Int {
        var goods = day.facts.digs[a.index] and day.goodsWithin(s, town, reach)
        if (goods == 0) return -1
        val stock = s.settlements[town].stock
        val enough = CraftRates.KEEP * day.members(s, town)
        val anyway = !day.isDone(town, a.index)
        var best = -1
        while (goods != 0) {
            val good = goods.countTrailingZeroBits()
            goods = goods and (goods - 1)
            if ((anyway || stock[good] < enough) && (best < 0 || stock[good] < stock[best])) best = good
        }
        return best
    }

    private companion object {
        const val FULL = 100
    }
}
