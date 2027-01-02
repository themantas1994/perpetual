package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates

/**
 * One day of wear of every record (spec 5.10), all causes together, and the end of those that reach 0. It runs after the world's
 * turn, which has counted the first day of a flood down by then.
 */
internal class RecordWear {
    /** For each node the tile of a record of it that was destroyed today, -1 for none. */
    var lostAt = IntArray(0)
        private set

    /** Tiles within reach of a warned settlement. */
    private var warned = BooleanArray(0)

    fun wear(s: SimState, ctx: SimContext) {
        if (lostAt.size != s.tree.nodes.size) lostAt = IntArray(s.tree.nodes.size)
        lostAt.fill(-1)
        // The player may have destroyed some since yesterday
        for (i in ctx.events.indices) {
            val event = ctx.events[i]
            if (event.kind != EventKind.RECORD_LOST) continue
            for (node in s.tree.nodes.indices) if (s.tree.nodes[node].id == event.tag) lostAt[node] = event.tile
        }
        val records = s.records
        if (records.isEmpty()) return
        markWarned(s)
        var acid = false
        for (i in s.world.bodies.indices) acid = acid || s.world.bodies[i].acid > 0f

        var kept = 0
        for (i in records.indices) {
            val record = records[i]
            record.condition -= todays(s, record, acid)
            if (record.condition > 0f) {
                records[kept++] = record
            } else {
                record.condition = 0f
                lostAt[record.node] = record.tile
                ctx.events += SimEvent(
                    s.tick,
                    EventKind.RECORD_LOST,
                    other = record.id,
                    tile = record.tile,
                    tag = s.tree.nodes[record.node].id,
                    keep = true,
                )
            }
        }
        while (records.size > kept) records.removeAt(records.size - 1)
    }

    private fun todays(s: SimState, record: Record, acid: Boolean): Float {
        val world = s.world
        val t = record.tile
        var wear = KnowledgeRates.WEAR_A_YEAR[record.material.ordinal] / Limits.DAYS_PER_YEAR
        if (world.fireDays[t] > 0) {
            val hard = record.material == RecordMaterial.CLAY || record.material == RecordMaterial.STONE
            wear += if (hard) KnowledgeRates.HARD_FIRE_WEAR else KnowledgeRates.FIRE_WEAR
        }
        if (world.floodDays[t].toInt() == WorldRates.FLOOD_DAYS - 1) wear += KnowledgeRates.FLOOD_WEAR
        if (acid) wear += KnowledgeRates.ACID_WEAR * acidBeside(s, t)
        if (warned.isNotEmpty() && warned[t]) wear *= KnowledgeRates.WARNED_SHARE
        if (world.siteType[t].toInt() == SiteType.SCHOOL.ordinal) wear *= KnowledgeRates.LIBRARY_SHARE
        return wear
    }

    /** The acid of the sourest water on the tile or beside it. */
    private fun acidBeside(s: SimState, t: TileIndex): Float {
        val world = s.world
        val side = world.side
        var worst = 0f
        for (y in maxOf(0, t / side - 1)..minOf(side - 1, t / side + 1)) {
            for (x in maxOf(0, t % side - 1)..minOf(side - 1, t % side + 1)) {
                val id = world.water[y * side + x].toInt() and 0xFF
                if (id != 0) worst = maxOf(worst, checkNotNull(world.body(id)).acid)
            }
        }
        return worst
    }

    private fun markWarned(s: SimState) {
        if (warned.size != s.world.tiles) warned = BooleanArray(s.world.tiles)
        warned.fill(false)
        val side = s.world.side
        val range = KnowledgeRates.WARNED_RANGE
        for (i in s.settlements.indices) {
            val town = s.settlements[i]
            if (town.aid[Aid.WARNING.ordinal] <= 0f) continue
            val x = town.home % side
            for (y in maxOf(0, town.home / side - range)..minOf(side - 1, town.home / side + range)) {
                warned.fill(true, y * side + maxOf(0, x - range), y * side + minOf(side - 1, x + range) + 1)
            }
        }
    }
}
