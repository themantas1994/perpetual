package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MaterialsTest {
    /** The table of spec 2.2: name, hardness, edge, fertility, poison, fuel, deposits, colour. */
    private val table = """
        Loam|2 0 7 0 0||7A5C3A
        Black soil|2 0 9 0 0||3E3026
        Sand|1 0 1 0 0||E3CF94
        Clay|3 0 4 0 0||B5714A
        Peat|1 0 5 0 5||4A3B2A
        Gravel|5 3 1 0 0||9A958A
        Limestone|5 2 2 0 0||CFC8B0
        Granite|8 3 0 0 0||8C8080
        Basalt|7 5 1 0 0||4C4F55
        Flint chalk|7 9 2 0 0||D9D9CC
        Obsidian|6 10 0 0 0||22202A
        Copper rock|5 2 0 0 0|COPPER 7|5E8C6A
        Tin rock|7 3 0 0 0|TIN 6|7D7468
        Lead-silver rock|5 2 0 1 0|LEAD 7,PRECIOUS_METAL 3|6F7480
        Gold quartz|7 5 0 0 0|PRECIOUS_METAL 6|D8C98F
        Red ironstone|6 2 0 0 0|IRON 8|8E3F2C
        Bog iron|3 0 3 0 0|IRON 4|7B4A2B
        Lodestone rock|6 3 0 0 0|IRON 7,LODESTONE 7|3B3D45
        Sulfur rock|3 1 0 2 1|SULFUR 8|D6C531
        Saltpetre earth|2 0 3 0 0|SALTPETRE 6|C9BFA6
        Coal seam|3 1 0 0 6|COAL 8|26262A
        Oil sand|1 0 0 2 6|OIL 7|3A3228
        Bauxite earth|3 0 2 0 0|BAUXITE 7|A9532F
        Uranium rock|6 2 0 0 0|URANIUM 5|6B7B3C
    """.trimIndent().lines()

    private fun describe(m: Material): String {
        val numbers = listOf(m.hardness, m.edge, m.fertility, m.poison, m.fuel).joinToString(" ") { it.toInt().toString() }
        val deposits = Deposit.entries.filter {
            m.deposits[it.ordinal] > 0
        }.joinToString(",") { "${it.name} ${m.deposits[it.ordinal].toInt()}" }
        return "${m.name}|$numbers|$deposits|${"%06X".format(m.colour and 0xFFFFFF)}"
    }

    @Test
    fun `the data file holds the table of the specification`() {
        val materials = loadMaterials()
        assertEquals(table, materials.map(::describe))
        assertEquals((0..23).toList(), materials.map { it.id })
        assertEquals(List(24) { 0xFF }, materials.map { it.colour ushr 24 })
    }

    @Test
    fun `each load gives new objects, so a world may change its own`() {
        loadMaterials()[0].fertility = 0f
        assertEquals(7f, loadMaterials()[0].fertility)
    }
}
