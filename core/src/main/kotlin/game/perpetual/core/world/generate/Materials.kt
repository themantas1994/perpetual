package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.ResourceTag
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private class MaterialFile(val materials: List<MaterialEntry>)

@Serializable
private class MaterialEntry(
    val id: Int,
    val name: String,
    val colour: String,
    val hardness: Float,
    val edge: Float,
    val fertility: Float,
    val poison: Float,
    val fuel: Float,
    val deposits: Map<String, Float>,
)

/** The materials of `materials.json` (spec 2.2), as new objects that a world may change. */
internal fun loadMaterials(): List<Material> {
    val stream = checkNotNull(MaterialFile::class.java.getResourceAsStream("/materials.json")) { "materials.json is missing" }
    val text = stream.use { it.readBytes() }.decodeToString()
    // A deposit has the same key as its resource tag
    val keys = Deposit.entries.map { ResourceTag.valueOf(it.name).key }
    return Json.decodeFromString(MaterialFile.serializer(), text).materials.mapIndexed { index, m ->
        require(m.id == index) { "material ${m.name} has id ${m.id} in position $index" }
        require(keys.containsAll(m.deposits.keys)) { "material ${m.name} has an unknown deposit: ${m.deposits.keys}" }
        val deposits = FloatArray(keys.size) { m.deposits[keys[it]] ?: 0f }
        val colour = 0xFF000000.toInt() or m.colour.removePrefix("#").toInt(16)
        Material(m.id, m.name, colour, m.hardness, m.edge, m.fertility, m.poison, m.fuel, deposits)
    }
}
