package game.perpetual.app.screens.inspector

import android.content.res.Resources
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.humans.appearanceKeys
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

        val seen = assertWords(views)
        // The plants have no fixture here; their two labels are asked for by name
        for (label in listOf("plant", "biomass")) assertNotNull(InspectorText.label(label), label)
        assertNotNull(InspectorText.section("plants"))
        assertEquals(Deposit.entries.size, seen.count { it in DEPOSITS })
    }

    /** Every label and section has words, and so has every value that is a key. Returns the labels seen. */
    private fun assertWords(views: List<InspectView>): Set<String> {
        val seen = HashSet<String>()
        for ((key, rows) in views.flatMap { it.sections }) {
            assertNotNull(InspectorText.section(key), "section $key")
            for (row in rows) {
                val label = when (row) {
                    is Row.Value -> row.label
                    is Row.Bar -> row.label
                    is Row.Link -> row.label
                    is Row.Story -> continue
                }
                seen += label
                if (!label.startsWith("node:")) assertNotNull(InspectorText.label(label), "label $label")
                if (row is Row.Value && label in KEYED) assertNotNull(InspectorText.value(label, row.value), "value $label ${row.value}")
                if (row is Row.Value && row.value.startsWith("instinct:")) {
                    assertNotNull(InspectorKeys.instincts[row.value.substringAfter(':')], row.value)
                }
            }
        }
        return seen
    }

    @Test
    fun `every key of everything else in a full world has a string`() {
        val s = makeFullState()
        val views = ArrayList<InspectView>()
        for (i in 0 until s.humans.count) views += describe(s, Ref.Human(s.humans.id[i]))
        for (i in 0 until s.animals.count) views += describe(s, Ref.Animal(s.animals.id[i]))
        for (town in s.settlements) views += describe(s, Ref.Settlement(town.id))
        for (record in s.records) views += describe(s, Ref.Record(record.id))
        for (soul in s.souls) views += describe(s, Ref.Soul(soul.id))

        assertWords(views)
    }

    /** What a fixture may not happen to hold: every entry of each list that `describe` takes keys from. */
    @Test
    fun `every entry of every list has a string`() {
        fun key(e: Enum<*>) = e.name.split('_').joinToString("") { w -> w.lowercase().replaceFirstChar(Char::uppercaseChar) }
            .replaceFirstChar(Char::lowercaseChar)
        for (e in Trait.entries) assertNotNull(InspectorText.label(key(e)), key(e))
        for (e in Tol.entries) assertNotNull(InspectorText.label(key(e)), key(e))
        for (e in Counter.entries) assertNotNull(InspectorText.label(key(e)), key(e))
        for (e in Need.entries) assertNotNull(InspectorText.label(if (e == Need.FATIGUE) "tiredness" else key(e)), key(e))
        for (e in Good.entries) assertNotNull(InspectorText.label("stock" + key(e).replaceFirstChar(Char::uppercaseChar)), key(e))
        for (e in Aid.entries) assertNotNull(InspectorText.label("aid" + key(e).replaceFirstChar(Char::uppercaseChar)), key(e))
        for (e in Purpose.entries) assertNotNull(InspectorText.value("purpose", key(e)), key(e))
        for (e in DeathCause.entries) assertNotNull(InspectorText.value("cause", key(e)), key(e))
        for (e in Instinct.entries) assertNotNull(InspectorKeys.instincts[key(e)], key(e))
        for (e in BondKind.entries) assertNotNull(InspectorText.label("bond" + key(e).replaceFirstChar(Char::uppercaseChar)), key(e))
        for (band in listOf(0f, 0.5f, 1f)) {
            for (look in appearanceKeys(FloatArray(6) { band })) assertNotNull(InspectorText.value("lookSkin", look), look)
        }
    }

    @Test
    fun `ids become words where there is no string`() {
        assertEquals("sharp stone", Names.plain("sharp-stone"))
        assertEquals("light fire", Names.plain("lightFire"))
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
        val KEYED = setOf(
            "flow", "site", "writtenOn", "sex", "purpose", "cause", "hearth",
            "lookSkin", "lookHairColour", "lookHairCurl", "lookEyes", "lookHeight", "lookBuild",
        )
        val DEPOSITS = setOf(
            "copper", "tin", "lead", "iron", "preciousMetal", "lodestone",
            "sulfur", "saltpetre", "coal", "oil", "bauxite", "uranium",
        )
    }
}
