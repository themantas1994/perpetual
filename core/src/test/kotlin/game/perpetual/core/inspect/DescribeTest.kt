package game.perpetual.core.inspect

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private fun SimState.look(t: TileIndex): InspectView = describe(this, Ref.Tile(t))

private fun InspectView.section(key: String): List<Row>? = sections.firstOrNull { it.first == key }?.second

private fun InspectView.keys(): List<String> = sections.map { it.first }

class DescribeTest {
    @Test
    fun `a land tile shows its material and properties`() {
        val s = makeState()
        val rock = s.addMaterial(hardness = 8f, edge = 3f, fertility = 1f, poison = 2f, fuel = 4f)
        val t = s.tile(2, 3)
        s.paint(rock, t)

        val view = s.look(t)

        assertFalse(view.gone)
        assertEquals(Ref.Tile(t), view.ref)
        assertEquals("Test $rock", view.title)
        assertEquals(
            listOf(
                Row.Value("material", "Test $rock"),
                Row.Bar("hardness", 8f, 10f),
                Row.Bar("edge", 3f, 10f),
                Row.Bar("fertility", 1f, 10f),
                Row.Bar("poison", 2f, 10f),
                Row.Bar("fuel", 4f, 10f),
            ),
            view.section("land"),
        )
        assertEquals(listOf("land", "ground", "site"), view.keys())
    }

    @Test
    fun `deposits show what is left of them`() {
        val s = makeState()
        val rock = s.addMaterial(deposits = arrayOf(Deposit.COPPER to 7f, Deposit.PRECIOUS_METAL to 3f))
        val t = s.tile(1, 1)
        s.paint(rock, t)
        s.world.mined[t] = 50

        assertEquals(
            listOf(Row.Bar("copper", 3.5f, 10f), Row.Bar("preciousMetal", 1.5f, 10f), Row.Value("mined", "50")),
            s.look(t).section("deposits"),
        )

        s.world.mined[t] = 100
        assertEquals(Row.Bar("copper", 0f, 10f), s.look(t).section("deposits")!!.first())
    }

    @Test
    fun `poison and fuel are what the tile has now`() {
        val s = makeState()
        val rock = s.addMaterial(poison = 1f, deposits = arrayOf(Deposit.URANIUM to 5f, Deposit.COAL to 8f))
        val t = s.tile(1, 1)
        s.paint(rock, t)
        s.world.taint[t] = 20

        val land = s.look(t).section("land")!!

        // 1 + 20 / 10 + 0.3 x 5 of uranium, and half of the coal
        assertTrue(Row.Bar("poison", 4.5f, 10f) in land)
        assertTrue(Row.Bar("fuel", 4f, 10f) in land)
    }

    @Test
    fun `a land tile shows its moisture, fatigue and pollution`() {
        val s = makeState()
        val t = s.tile(4, 4)
        s.world.moisture[t] = 60
        s.world.fatigue[t] = 25
        s.world.taint[t] = 10

        assertEquals(
            listOf(Row.Bar("moisture", 60f, 100f), Row.Bar("fatigue", 25f, 100f), Row.Bar("pollution", 10f, 100f)),
            s.look(t).section("ground"),
        )
    }

    @Test
    fun `a water tile shows its body and the land under it`() {
        val s = makeState()
        val body = s.addBody(WaterKind.SEA, salt = 8f, poison = 1f, acid = 2f, nourishment = 6f)
        val t = s.tile(5, 5)
        s.flow(body, t)

        val view = s.look(t)

        assertEquals(body.name, view.title)
        assertEquals(
            listOf(
                Row.Value("body", body.name),
                Row.Value("flow", "sea"),
                Row.Bar("salt", 8f, 10f),
                Row.Bar("poison", 1f, 10f),
                Row.Bar("acid", 2f, 10f),
                Row.Bar("nourishment", 6f, 10f),
            ),
            view.section("water"),
        )
        // Moisture, fatigue and pollution belong to dry land
        assertEquals(listOf("water", "land", "site"), view.keys())
        assertTrue(Row.Value("material", "Loam") in view.section("land")!!)
    }

    @Test
    fun `a body with an id above 127 is found`() {
        val s = makeState()
        repeat(199) { s.addBody() }
        val last = s.addBody(WaterKind.LAKE)
        s.flow(last, 0)

        assertEquals(last.name, s.look(0).title)
    }

    @Test
    fun `a tile shows its site or that there is none`() {
        val s = makeState()
        val t = s.tile(3, 3)
        assertEquals(listOf(Row.Value("site", "none")), s.look(t).section("site"))

        s.build(SiteType.STONE_HOUSE, t, condition = 70)

        assertEquals(
            listOf(Row.Value("site", "stoneHouse"), Row.Value("level", "3"), Row.Bar("condition", 70f, 100f)),
            s.look(t).section("site"),
        )
    }

    @Test
    fun `plants that grow on the tile are listed`() {
        val s = makeState()
        val grass = s.addPlant()
        s.addPlant()
        val tree = s.addPlant()
        val t = s.tile(0, 1)
        s.grow(grass, t, 40)
        s.grow(tree, t, 100)

        assertEquals(
            listOf(
                Row.Value("plant", "Plant $grass"),
                Row.Bar("biomass", 40f, 100f),
                Row.Value("plant", "Plant $tree"),
                Row.Bar("biomass", 100f, 100f),
            ),
            s.look(t).section("plants"),
        )
    }

    @Test
    fun `records and people on the tile are listed, people in the order of their ids`() {
        val s = makeState()
        val t = s.tile(2, 2)
        val first = s.makeHuman { slot -> tile[slot] = t }
        val elsewhere = s.makeHuman { slot -> tile[slot] = t + 1 }
        val second = s.makeHuman { slot -> tile[slot] = t }
        // Removal swaps the last person into the free slot, so slot order is not id order
        val third = s.makeHuman { slot -> tile[slot] = t }
        s.humans.remove(s.humans.slotOf(first))
        s.records += Record(s.nextId++, 0, t, 0, RecordMaterial.CLAY, second, 0, 80f)
        s.records += Record(s.nextId++, 0, t + 1, 0, RecordMaterial.STONE, elsewhere, 0, 50f)

        val view = s.look(t)

        assertEquals(
            listOf(Row.Link("person", Ref.Human(second), "Person $second"), Row.Link("person", Ref.Human(third), "Person $third")),
            view.section("people"),
        )
        // Who stands there comes first, so that a crowded tile shows them at the top (spec 10.6)
        assertEquals("people", view.keys().first())
        assertEquals(
            listOf(
                Row.Value("record", "node:${s.tree.nodes[0].id}"),
                Row.Value("writtenOn", "clay"),
                Row.Bar("condition", 80f, 100f),
                Row.Link("openRecord", Ref.Record(s.records[0].id)),
            ),
            view.section("records"),
        )
    }

    @Test
    fun `an unknown id is gone, for every kind`() {
        val s = makeState()
        s.makeHuman()
        val refs = listOf(
            Ref.Tile(-1),
            Ref.Tile(s.world.tiles),
            Ref.Human(999),
            Ref.Human(-1),
            Ref.Animal(999),
            Ref.Settlement(999),
            Ref.Record(999),
            Ref.Soul(999),
        )
        for (ref in refs) {
            val view = describe(s, ref)
            assertTrue(view.gone, "$ref")
            assertEquals(ref, view.ref)
            assertTrue(view.sections.isEmpty(), "$ref")
        }
    }

    @Test
    fun `describing changes nothing`() {
        val s = makeFullState()
        val before = stateHash(s)

        for (t in 0 until s.world.tiles) assertFalse(s.look(t).gone)

        assertEquals(before, stateHash(s))
    }
}
