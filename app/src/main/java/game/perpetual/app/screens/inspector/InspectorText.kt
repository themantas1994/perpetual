package game.perpetual.app.screens.inspector

import android.content.res.Resources
import androidx.annotation.StringRes
import game.perpetual.app.R
import game.perpetual.app.ui.Season
import game.perpetual.app.ui.seasonOf
import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.Limits
import java.text.NumberFormat
import java.util.Locale

/** The words of the tree's own things, which `describe` names by id: `node:`, `action:` and `phenomenon:`. */
internal interface Names {
    fun node(id: String): String

    fun action(id: String): String

    fun phenomenon(id: String): String

    /** The id itself, as words. */
    object Plain : Names {
        override fun node(id: String) = plain(id)

        override fun action(id: String) = plain(id)

        override fun phenomenon(id: String) = plain(id)
    }

    companion object {
        /** `sharp-stone` and `sharpStone` are "sharp stone". */
        fun plain(id: String): String = id.replace('-', ' ').replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").lowercase()
    }
}

/** The values under these labels are the tick of a moment. */
private val MOMENTS = setOf("born", "died", "founded", "written", "waitingSince", "away", "epidemic")

/** The values under these labels are a number of days. */
private val DAYS = setOf("sickDays", "pregnancy")

/** The values under these labels are counts. */
private val COUNTS = setOf(
    "oldest", "members", "tame", "more", "queue", "pastLives", "bondStrength",
    "groupYears", "birthsAttended", "storesKept", "deathsSeen", "strangersMet", "debtsHeld", "landDisputes", "disputesSeen",
    "pupilsTaught", "crowdedLiving",
)

/**
 * The words for what `describe` sends: the one place that knows its keys. A key goes into [InspectorKeys]; a label whose value
 * is a key goes into [keyed], one whose value is a number into [valueText]. Any other value is a name from the world.
 */
internal object InspectorText {
    private val keyed = mapOf(
        "flow" to InspectorKeys.flows,
        "site" to InspectorKeys.sites,
        "writtenOn" to InspectorKeys.writingMaterials,
        "sex" to InspectorKeys.sexes,
        "purpose" to InspectorKeys.purposes,
        "cause" to InspectorKeys.causes,
        "owner" to mapOf("wild" to R.string.inspector_owner_wild),
        "hearth" to mapOf("lit" to R.string.inspector_hearth_lit, "out" to R.string.inspector_hearth_out),
        "doing" to mapOf("nothing" to R.string.inspector_doing_nothing),
    ) + listOf("lookSkin", "lookHairColour", "lookHairCurl", "lookEyes", "lookHeight", "lookBuild").associateWith { InspectorKeys.looks }

    @StringRes
    fun section(key: String): Int? = InspectorKeys.sections[key]

    @StringRes
    fun label(key: String): Int? = InspectorKeys.labels[key]

    /** Null if the value under this label is not a key, or is one that is not known. */
    @StringRes
    fun value(label: String, value: String): Int? = keyed[label]?.get(value)

    /** A number as the device writes it, with one decimal at most. */
    fun number(value: Float, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)

    /** "Year 3, spring". */
    fun moment(res: Resources, tick: Int): String {
        val season = when (seasonOf(tick)) {
            Season.SPRING -> R.string.world_season_spring
            Season.SUMMER -> R.string.world_season_summer
            Season.AUTUMN -> R.string.world_season_autumn
            Season.WINTER -> R.string.world_season_winter
        }
        return res.getString(R.string.inspector_when, yearOf(tick), res.getString(season))
    }

    /** A label as shown: a word, the name of a node, or the key itself. */
    fun labelText(res: Resources, label: String, names: Names = Names.Plain): String =
        label(label)?.let(res::getString) ?: named(res, label, names) ?: label

    private fun named(res: Resources, key: String, names: Names): String? {
        val id = key.substringAfter(':', "")
        if (id.isEmpty()) return null
        return when (key.substringBefore(':')) {
            "node" -> names.node(id)
            "action" -> names.action(id)
            "phenomenon" -> names.phenomenon(id)
            "instinct" -> InspectorKeys.instincts[id]?.let(res::getString)
            else -> null
        }
    }

    /** A value of a row as it is shown. A key that is not known is shown as it is. */
    fun valueText(res: Resources, label: String, value: String, locale: Locale, names: Names = Names.Plain): String {
        value(label, value)?.let { return res.getString(it) }
        named(res, value, names)?.let { return it }
        val whole = value.toIntOrNull()
        return when {
            label == "level" || label in COUNTS -> whole?.let { NumberFormat.getIntegerInstance(locale).format(it) }

            label == "mined" -> whole?.let { NumberFormat.getPercentInstance(locale).format(it / 100.0) }

            label in MOMENTS -> whole?.let { moment(res, it) }

            label in DAYS -> whole?.let { res.getQuantityString(R.plurals.inspector_days, it, it) }

            label == "age" -> whole?.let {
                val years = it / Limits.DAYS_PER_YEAR
                if (years > 0) {
                    res.getQuantityString(R.plurals.inspector_years, years, years)
                } else {
                    res.getQuantityString(R.plurals.inspector_days, it, it)
                }
            }

            // Stores and help
            label.startsWith("stock") || label.startsWith("aid") -> value.toFloatOrNull()?.let { number(it, locale) }

            else -> null
        } ?: value
    }
}
