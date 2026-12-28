package game.perpetual.app.screens.inspector

import android.content.res.Resources
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.inspect.describe
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Locale

/** Every key that `describe` can send has words. */
class InspectorTextTest {
    /** A tile with something of everything: each deposit, each kind of water, site and record material. */
    @Test
    fun `every key of a tile has a string`() {
        val s = makeState()
        s.world.materials[0].deposits.fill(5f)
        s.world.mined[0] = 10
        s.world.water[1] = 1
        s.makeHuman { slot -> tile[slot] = 0 }
        for (material in RecordMaterial.entries) s.records += Record(s.nextId++, 0, 0, 0, material, 1, 0, 50f)
        val views = ArrayList(listOf(describe(s, Ref.Tile(0))))
        for (kind in WaterKind.entries) {
            s.world.bodies.clear()
            s.world.bodies += WaterBody(1, "Water", kind, 0f, 0f, 1f, 5f)
            views += describe(s, Ref.Tile(1))
        }
        for (type in SiteType.entries) {
            s.world.siteType[0] = type.ordinal.toByte()
            views += describe(s, Ref.Tile(0))
        }

        val seen = HashSet<String>()
        for ((key, rows) in views.flatMap { it.sections }) {
            assertNotNull(InspectorText.section(key), "section $key")
            for (row in rows) {
                val label = when (row) {
                    is Row.Value -> row.label
                    is Row.Bar -> row.label
                    else -> error("a tile has only values and bars, not $row")
                }
                seen += label
                assertNotNull(InspectorText.label(label), "label $label")
                if (row is Row.Value && label in setOf("flow", "site", "writtenOn")) {
                    assertNotNull(InspectorText.value(label, row.value), "value $label ${row.value}")
                }
            }
        }
        // The plants have no fixture here; their two labels are asked for by name
        for (label in listOf("plant", "biomass")) assertNotNull(InspectorText.label(label), label)
        assertNotNull(InspectorText.section("plants"))
        assertEquals(Deposit.entries.size, seen.count { it in DEPOSITS })
    }

    @Test
    fun `an unknown key has no string, and names are left as they are`() {
        assertNull(InspectorText.section("nothing"))
        assertNull(InspectorText.label("nothing"))
        assertNull(InspectorText.value("flow", "nothing"))
        assertNull(InspectorText.value("material", "river"))
    }

    @Test
    fun `the section of a view that could not be read has a string`() {
        assertNotNull(InspectorText.section("inspect_error"))
    }

    @Test
    fun `a level or a share that is not a whole number is shown as it is`() {
        val res = Resources(null, null, null)
        for (label in listOf("level", "mined")) {
            assertEquals("2.5", InspectorText.valueText(res, label, "2.5", Locale.UK))
            assertEquals("", InspectorText.valueText(res, label, "", Locale.UK))
        }
        assertEquals("40%", InspectorText.valueText(res, "mined", "40", Locale.UK))
    }

    @Test
    fun `numbers are written as the locale does`() {
        assertEquals("3.5", InspectorText.number(3.5f, Locale.UK))
        assertEquals("3,5", InspectorText.number(3.5f, Locale.GERMANY))
        assertEquals("10", InspectorText.number(10f, Locale.UK))
        assertEquals("6.7", InspectorText.number(6.666667f, Locale.UK))
    }

    private companion object {
        val DEPOSITS = setOf(
            "copper", "tin", "lead", "iron", "preciousMetal", "lodestone",
            "sulfur", "saltpetre", "coal", "oil", "bauxite", "uranium",
        )
    }
}
