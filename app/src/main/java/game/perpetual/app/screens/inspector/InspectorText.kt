package game.perpetual.app.screens.inspector

import android.content.res.Resources
import androidx.annotation.StringRes
import game.perpetual.app.R
import java.text.NumberFormat
import java.util.Locale

/**
 * The words for what `describe` sends: the one place that knows its keys. A new section or label goes into [sections] or
 * [labels]; a label whose value is a key goes into [keyed], one whose value is a number into [valueText]. Any other value is a
 * name from the world.
 */
internal object InspectorText {
    private val sections = mapOf(
        "water" to R.string.inspector_section_water,
        "land" to R.string.inspector_section_land,
        "deposits" to R.string.inspector_section_deposits,
        "ground" to R.string.inspector_section_ground,
        "site" to R.string.inspector_section_site,
        "plants" to R.string.inspector_section_plants,
        "records" to R.string.inspector_section_records,
        "people" to R.string.inspector_section_people,
        // Sent with no rows by a session that could not read the view (spec 11.2)
        "inspect_error" to R.string.inspector_section_inspect_error,
    )

    private val labels = mapOf(
        "material" to R.string.inspector_label_material,
        "hardness" to R.string.inspector_label_hardness,
        "edge" to R.string.inspector_label_edge,
        "fertility" to R.string.inspector_label_fertility,
        "poison" to R.string.inspector_label_poison,
        "fuel" to R.string.inspector_label_fuel,
        "copper" to R.string.inspector_label_copper,
        "tin" to R.string.inspector_label_tin,
        "lead" to R.string.inspector_label_lead,
        "iron" to R.string.inspector_label_iron,
        "preciousMetal" to R.string.inspector_label_precious_metal,
        "lodestone" to R.string.inspector_label_lodestone,
        "sulfur" to R.string.inspector_label_sulfur,
        "saltpetre" to R.string.inspector_label_saltpetre,
        "coal" to R.string.inspector_label_coal,
        "oil" to R.string.inspector_label_oil,
        "bauxite" to R.string.inspector_label_bauxite,
        "uranium" to R.string.inspector_label_uranium,
        "mined" to R.string.inspector_label_mined,
        "body" to R.string.inspector_label_body,
        "flow" to R.string.inspector_label_flow,
        "salt" to R.string.inspector_label_salt,
        "acid" to R.string.inspector_label_acid,
        "nourishment" to R.string.inspector_label_nourishment,
        "moisture" to R.string.inspector_label_moisture,
        "fatigue" to R.string.inspector_label_fatigue,
        "pollution" to R.string.inspector_label_pollution,
        "site" to R.string.inspector_label_site,
        "level" to R.string.inspector_label_level,
        "condition" to R.string.inspector_label_condition,
        "plant" to R.string.inspector_label_plant,
        "biomass" to R.string.inspector_label_biomass,
        "record" to R.string.inspector_label_record,
        "writtenOn" to R.string.inspector_label_written_on,
        "person" to R.string.inspector_label_person,
    )

    private val flows = mapOf(
        "river" to R.string.inspector_flow_river,
        "lake" to R.string.inspector_flow_lake,
        "sea" to R.string.inspector_flow_sea,
    )

    private val sites = mapOf(
        "none" to R.string.inspector_site_none,
        "hut" to R.string.inspector_site_hut,
        "house" to R.string.inspector_site_house,
        "stoneHouse" to R.string.inspector_site_stone_house,
        "concreteHouse" to R.string.inspector_site_concrete_house,
        "tower" to R.string.inspector_site_tower,
        "field" to R.string.inspector_site_field,
        "store" to R.string.inspector_site_store,
        "well" to R.string.inspector_site_well,
        "channel" to R.string.inspector_site_channel,
        "road" to R.string.inspector_site_road,
        "bridge" to R.string.inspector_site_bridge,
        "wall" to R.string.inspector_site_wall,
        "workshop" to R.string.inspector_site_workshop,
        "powerWorks" to R.string.inspector_site_power_works,
        "school" to R.string.inspector_site_school,
        "hospital" to R.string.inspector_site_hospital,
    )

    private val writingMaterials = mapOf(
        "clay" to R.string.inspector_record_clay,
        "stone" to R.string.inspector_record_stone,
        "hide" to R.string.inspector_record_hide,
        "paper" to R.string.inspector_record_paper,
        "print" to R.string.inspector_record_print,
        "digital" to R.string.inspector_record_digital,
    )

    private val keyed = mapOf("flow" to flows, "site" to sites, "writtenOn" to writingMaterials)

    @StringRes
    fun section(key: String): Int? = sections[key]

    @StringRes
    fun label(key: String): Int? = labels[key]

    /** Null if the value under this label is not a key, or is one that is not known. */
    @StringRes
    fun value(label: String, value: String): Int? = keyed[label]?.get(value)

    /** A number as the device writes it, with one decimal at most. */
    fun number(value: Float, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)

    /** A value of a row as it is shown. A key that is not known is shown as it is. */
    fun valueText(res: Resources, label: String, value: String, locale: Locale): String {
        value(label, value)?.let { return res.getString(it) }
        return when (label) {
            "level" -> value.toIntOrNull()?.let { NumberFormat.getIntegerInstance(locale).format(it) }
            "mined" -> value.toIntOrNull()?.let { NumberFormat.getPercentInstance(locale).format(it / 100.0) }
            else -> null
        } ?: value
    }
}
