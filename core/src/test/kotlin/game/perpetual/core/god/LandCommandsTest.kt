package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.world.EnvironmentSystem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 8.1, the commands about records, sites, tiles and settlements. */
class LandCommandsTest {
    private val god = God()
    private val s = god.s
    private val w = s.world
    private val t = god.tile(4, 4)

    // RemoveRecord

    @Test
    fun `T-GOD-1 RemoveRecord destroys a record and tells of it`() {
        s.records += Record(10, 2, t, 0, RecordMaterial.CLAY, -1, 0, 80f)
        s.records += Record(11, 3, t, 0, RecordMaterial.CLAY, -1, 0, 80f)

        god.ok(Command.RemoveRecord(10))

        assertEquals(listOf(11), s.records.map { it.id })
        val lost = god.events(EventKind.RECORD_LOST).single()
        assertEquals(10, lost.other)
        assertEquals(t, lost.tile)
        assertEquals(s.tree.nodes[2].id, lost.tag)
        assertTrue(lost.keep)
    }

    @Test
    fun `T-GOD-1 RemoveRecord is refused for an unknown record`() {
        god.refused(Refusal.NOT_FOUND, Command.RemoveRecord(10))
    }

    // EditSite

    @Test
    fun `T-GOD-1 EditSite places, changes and removes a site`() {
        w.tended[t] = 40

        god.ok(Command.EditSite(t, SiteType.FIELD, 3, 80))
        assertEquals(SiteType.FIELD.ordinal, w.siteType[t].toInt())
        assertEquals(3, w.siteLevel[t].toInt())
        assertEquals(80, w.siteCondition[t].toInt())
        assertEquals(0, w.tended[t].toInt())

        w.tended[t] = 40
        god.ok(Command.EditSite(t, SiteType.HOUSE, 10, 100))
        assertEquals(SiteType.HOUSE.ordinal, w.siteType[t].toInt())
        assertEquals(0, w.tended[t].toInt())

        god.ok(Command.EditSite(t, SiteType.NONE, 0, 0))
        assertEquals(0, w.siteType[t].toInt())
        assertEquals(0, w.siteLevel[t].toInt())
        assertEquals(0, w.siteCondition[t].toInt())
    }

    @Test
    fun `a site in no condition is gone`() {
        god.ok(Command.EditSite(t, SiteType.HUT, 2, 100))

        god.ok(Command.EditSite(t, SiteType.HUT, 2, 0))

        assertEquals(0, w.siteType[t].toInt())
    }

    @Test
    fun `T-GOD-1 EditSite is refused off the map, on water and out of range`() {
        god.refused(Refusal.OUT_OF_MAP, Command.EditSite(-1, SiteType.HUT, 1, 100))
        god.refused(Refusal.OUT_OF_MAP, Command.EditSite(w.tiles, SiteType.HUT, 1, 100))
        for ((level, condition) in listOf(-1 to 100, 11 to 100, 1 to -1, 1 to 101)) {
            god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditSite(t, SiteType.HUT, level, condition))
        }
        god.water(god.tile(9, 9))
        god.refused(Refusal.ON_WATER, Command.EditSite(god.tile(9, 9), SiteType.HUT, 1, 100))
        god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditSite(t, SiteType.BRIDGE, 1, 100))
    }

    @Test
    fun `a bridge stands on water, and who is on one that is removed goes ashore`() {
        val over = god.tile(9, 9)
        god.water(over)
        god.ok(Command.EditSite(over, SiteType.BRIDGE, 2, 100))
        assertEquals(SiteType.BRIDGE.ordinal, w.siteType[over].toInt())
        val id = s.makeHuman { tile[it] = over }

        god.ok(Command.EditSite(over, SiteType.NONE, 0, 0))

        val now = s.humans.tile[s.humans.slotOf(id)]
        assertEquals(0, w.water[now].toInt())
        assertEquals(0, w.siteType[over].toInt())
    }

    // EditTile

    private fun values(tile: Int) = listOf(w.moisture[tile].toInt(), w.fatigue[tile].toInt(), w.taint[tile].toInt())

    @Test
    fun `T-GOD-1 EditTile sets the values once`() {
        w.fatigue[t] = 7

        god.ok(Command.EditTile(t, moisture = 60, taint = 100))

        assertEquals(listOf(60, 7, 100), values(t))
        assertTrue(w.holds.isEmpty())
    }

    @Test
    fun `a held tile is put back after every day until it is released`() {
        val environment = EnvironmentSystem()
        god.ok(Command.EditTile(t, moisture = 90, fatigue = 50, hold = true))
        assertEquals(listOf(90, 50, 0), values(t))

        repeat(40) {
            w.fatigue[t] = 1
            environment.update(s, god.ctx)
            s.tick++
            assertEquals(90, w.moisture[t].toInt())
            assertEquals(50, w.fatigue[t].toInt())
        }

        god.ok(Command.EditTile(t, fatigue = 20, hold = true))
        assertEquals(1, w.holds.size, "one hold a tile")
        assertEquals(null, w.holds.single().moisture)
        assertEquals(20, w.holds.single().fatigue)

        god.ok(Command.EditTile(t, moisture = 10))
        assertTrue(w.holds.isEmpty(), "set once, which releases the hold")

        god.ok(Command.EditTile(t, taint = 5, hold = true))
        god.ok(Command.EditTile(t))
        assertTrue(w.holds.isEmpty(), "no values and no hold only releases")
        assertEquals(5, w.taint[t].toInt())

        god.ok(Command.EditTile(t, taint = 5, hold = true))
        god.ok(Command.EditTile(t, hold = true))
        assertTrue(w.holds.isEmpty(), "a hold of nothing is none")
    }

    @Test
    fun `T-GOD-1 EditTile is refused off the map, on water and out of range`() {
        god.refused(Refusal.OUT_OF_MAP, Command.EditTile(-1, moisture = 1))
        god.refused(Refusal.OUT_OF_MAP, Command.EditTile(w.tiles, moisture = 1))
        god.water(god.tile(9, 9))
        god.refused(Refusal.ON_WATER, Command.EditTile(god.tile(9, 9), moisture = 1))
        god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditTile(t, moisture = 101))
        god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditTile(t, fatigue = -1))
        god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditTile(t, moisture = 5, taint = 101, hold = true))
    }

    // EditSettlement

    @Test
    fun `T-GOD-1 EditSettlement changes the name, the stock and the order`() {
        val town = god.town()
        town.stock[Good.WOOD.ordinal] = 4f
        town.stock[Good.FOOD.ordinal] = 30f
        town.keptFood = 20f

        god.ok(Command.EditSettlement(town.id, SettlementPatch(" Uru ", mapOf(Good.FOOD to 5f, Good.TIN to 2f), 70f)))

        assertEquals("Uru", town.name)
        assertEquals(5f, town.stock[Good.FOOD.ordinal])
        assertEquals(2f, town.stock[Good.TIN.ordinal])
        assertEquals(4f, town.stock[Good.WOOD.ordinal])
        assertEquals(70f, town.order)
        assertEquals(5f, town.keptFood, "no more food is kept than there is")

        god.ok(Command.EditSettlement(town.id, SettlementPatch()))
        assertEquals("Uru", town.name)
    }

    @Test
    fun `T-GOD-1 EditSettlement is refused for an unknown settlement, a bad value and an empty name`() {
        val town = god.town()
        god.refused(Refusal.NOT_FOUND, Command.EditSettlement(999, SettlementPatch(order = 1f)))
        val bad = listOf(
            SettlementPatch(order = -1f),
            SettlementPatch(order = 101f),
            SettlementPatch(order = Float.NaN),
            SettlementPatch(stock = mapOf(Good.FOOD to -1f)),
            SettlementPatch(stock = mapOf(Good.FOOD to Float.POSITIVE_INFINITY)),
            SettlementPatch(name = "Uru", stock = mapOf(Good.WOOD to 1f, Good.TIN to -1f)),
        )
        for (patch in bad) god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditSettlement(town.id, patch))
        god.refused(Refusal.NAME_EMPTY, Command.EditSettlement(town.id, SettlementPatch(name = " ")))
    }

    // Others' commands

    @Test
    fun `commands of the other handlers are left to them`() {
        for (command in listOf(Command.Paint(intArrayOf(0), 0), Command.UndoPaint, Command.RemoveAnimal(1))) {
            assertEquals(null, god.handler.handle(s, command, god.ctx))
        }
    }
}
