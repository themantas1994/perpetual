package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.world.putAshore

private const val PERCENT = 100
private const val MOST_LEVEL = 10

/** The record is destroyed, which is told as when one wears out (spec 13.4). What it means for knowledge, `TransferSystem` sees. */
internal fun removeRecord(s: SimState, id: Int, ctx: SimContext): CommandResult {
    val at = s.records.indexOfFirst { it.id == id }
    if (at < 0) return refused(Refusal.NOT_FOUND)
    val record = s.records.removeAt(at)
    ctx.events += SimEvent(s.tick, EventKind.RECORD_LOST, other = id, tile = record.tile, tag = s.tree.nodes[record.node].id, keep = true)
    return CommandResult.Ok()
}

/** A bridge stands only on water and everything else only on land. A site in no condition is no site. */
internal fun editSite(s: SimState, c: Command.EditSite, ctx: SimContext): CommandResult {
    val w = s.world
    val t = c.tile
    if (t !in 0 until w.tiles) return refused(Refusal.OUT_OF_MAP)
    if (c.level !in 0..MOST_LEVEL || c.condition !in 0..PERCENT) return refused(Refusal.VALUE_OUT_OF_RANGE)
    val gone = c.type == SiteType.NONE || c.condition == 0
    if (!gone && c.type == SiteType.BRIDGE && !isWater(s, t)) return refused(Refusal.VALUE_OUT_OF_RANGE)
    if (!gone && c.type != SiteType.BRIDGE && isWater(s, t)) return refused(Refusal.ON_WATER)

    val hadBridge = w.siteType[t].toInt() == SiteType.BRIDGE.ordinal
    w.siteType[t] = if (gone) 0 else c.type.ordinal.toByte()
    w.siteLevel[t] = if (gone) 0 else c.level.toByte()
    w.siteCondition[t] = if (gone) 0 else c.condition.toByte()
    w.tended[t] = 0
    // Without the bridge there is nothing to stand on
    if (hadBridge && isWater(s, t) && w.siteType[t].toInt() != SiteType.BRIDGE.ordinal) {
        putAshore(s, BooleanArray(w.tiles).also { it[t] = true })
    }
    ctx.resources.rebuildNear(s, intArrayOf(t))
    return CommandResult.Ok()
}

/**
 * Sets values of a land tile. With `hold`, they replace any hold on the tile and `EnvironmentSystem` puts them back every day.
 * Without it the tile is released.
 */
internal fun editTile(s: SimState, c: Command.EditTile, ctx: SimContext): CommandResult {
    val w = s.world
    val t = c.tile
    if (t !in 0 until w.tiles) return refused(Refusal.OUT_OF_MAP)
    if (isWater(s, t)) return refused(Refusal.ON_WATER)
    val values = listOfNotNull(c.moisture, c.fatigue, c.taint)
    if (values.any { it !in 0..PERCENT }) return refused(Refusal.VALUE_OUT_OF_RANGE)

    c.moisture?.let { w.moisture[t] = it.toByte() }
    c.fatigue?.let { w.fatigue[t] = it.toByte() }
    c.taint?.let { w.taint[t] = it.toByte() }
    w.holds.removeAll { it.tile == t }
    if (c.hold && values.isNotEmpty()) w.holds += TileHold(t, c.moisture, c.fatigue, c.taint)
    ctx.resources.rebuildNear(s, intArrayOf(t))
    return CommandResult.Ok()
}

internal fun editSettlement(s: SimState, id: Int, patch: SettlementPatch, ctx: SimContext): CommandResult {
    val town = s.settlement(id) ?: return refused(Refusal.NOT_FOUND)
    val stockInRange = patch.stock.values.all { it >= 0f && it <= Float.MAX_VALUE }
    val order = patch.order
    if (!stockInRange || (order != null && order !in 0f..100f)) return refused(Refusal.VALUE_OUT_OF_RANGE)
    val name = patch.name?.trim()
    if (name != null && name.isEmpty()) return refused(Refusal.NAME_EMPTY)

    name?.let { town.name = it }
    order?.let { town.order = it }
    for (good in Good.entries) patch.stock[good]?.let { town.stock[good.ordinal] = it }
    town.keptFood = minOf(town.keptFood, town.stock[Good.FOOD.ordinal])
    // What is stored counts as within reach at home (2.13)
    if (patch.stock.isNotEmpty()) ctx.resources.rebuildNear(s, intArrayOf(town.home))
    return CommandResult.Ok()
}
