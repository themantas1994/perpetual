package game.perpetual.app.screens.inspector

import androidx.annotation.StringRes
import game.perpetual.app.R
import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import java.util.Locale

/** One choice of a [Field.Pick]: a word of the app, or a name from the world. */
internal class Option(val value: Int, @param:StringRes val word: Int? = null, val name: String? = null)

/** One value that the player can change. [arg] goes into a label that has a `%1$s`. */
internal sealed class Field(val id: String, @param:StringRes val label: Int, @param:StringRes val arg: Int? = null) {
    /** A slider. */
    class Amount(
        id: String,
        label: Int,
        val initial: Float,
        val range: ClosedFloatingPointRange<Float>,
        val whole: Boolean = false,
        arg: Int? = null,
    ) : Field(id, label, arg)

    /** A text box. */
    class Text(id: String, label: Int, val initial: String, val numeric: Boolean = false, arg: Int? = null) : Field(id, label, arg)

    class Pick(id: String, label: Int, val options: List<Option>, val initial: Int) : Field(id, label)

    class Check(id: String, label: Int, val initial: Boolean) : Field(id, label)
}

/** What Apply does. */
internal sealed interface Outcome {
    class Send(val command: Command) : Outcome

    /** Nothing was changed. */
    data object Unchanged : Outcome

    /** A text box holds no number that can be used. */
    data object NotANumber : Outcome
}

private class BadNumber : Exception()

/** The values that the player touched, by field id: a Float, a String, an Int or a Boolean. */
internal class Edits(private val values: Map<String, Any>, private val fields: Map<String, Field>) {
    /** The new value of a slider, or null if it is as it was. */
    fun amount(id: String): Float? = (values[id] as Float?)?.takeIf { it != (fields.getValue(id) as Field.Amount).initial }

    fun text(id: String): String? = (values[id] as String?)?.takeIf { it != (fields.getValue(id) as Field.Text).initial }

    /** The number in a text box, or null if it is as it was. */
    fun number(id: String): Float? {
        val typed = text(id) ?: return null
        return typed.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() } ?: throw BadNumber()
    }

    fun whole(id: String): Int? = number(id)?.let { if (it == it.toInt().toFloat()) it.toInt() else throw BadNumber() }

    fun pick(id: String): Int? = (values[id] as Int?)?.takeIf { it != (fields.getValue(id) as Field.Pick).initial }

    fun check(id: String): Boolean? = (values[id] as Boolean?)?.takeIf { it != (fields.getValue(id) as Field.Check).initial }

    /** What a slider holds now, changed or not. */
    fun amountNow(id: String): Float = values[id] as Float? ?: (fields.getValue(id) as Field.Amount).initial

    fun pickNow(id: String): Int = values[id] as Int? ?: (fields.getValue(id) as Field.Pick).initial

    fun checkNow(id: String): Boolean = values[id] as Boolean? ?: (fields.getValue(id) as Field.Check).initial
}

/**
 * The edit form of one thing, with the values it had when the form was opened. [again] opens it anew, for a command that carries the
 * values that were not touched too: in a running world they may have changed since.
 */
internal class Form(
    @param:StringRes val title: Int,
    val fields: List<Field>,
    val again: ((SimState) -> Form?)? = null,
    private val build: Edits.() -> Command?,
) {
    fun outcome(values: Map<String, Any>): Outcome = try {
        build(Edits(values, fields.associateBy { it.id }))?.let { Outcome.Send(it) } ?: Outcome.Unchanged
    } catch (_: BadNumber) {
        Outcome.NotANumber
    }

    /** Those of the [values] that the player changed, and not only touched. */
    fun changed(values: Map<String, Any>): Map<String, Any> = values.filter { (id, value) ->
        when (val field = fields.first { it.id == id }) {
            is Field.Amount -> value != field.initial
            is Field.Text -> value != field.initial
            is Field.Pick -> value != field.initial
            is Field.Check -> value != field.initial
        }
    }
}

private val NEEDS = mapOf(
    Need.HUNGER to R.string.inspector_need_hunger,
    Need.THIRST to R.string.inspector_need_thirst,
    Need.FATIGUE to R.string.inspector_need_tiredness,
    Need.COLD to R.string.inspector_need_cold,
    Need.SOCIAL to R.string.inspector_need_social,
)

private val TRAITS = mapOf(
    Trait.STRENGTH to R.string.inspector_trait_strength,
    Trait.ENDURANCE to R.string.inspector_trait_endurance,
    Trait.DEXTERITY to R.string.inspector_trait_dexterity,
    Trait.CURIOSITY to R.string.inspector_trait_curiosity,
    Trait.MEMORY to R.string.inspector_trait_memory,
    Trait.SOCIABILITY to R.string.inspector_trait_sociability,
    Trait.TEMPER to R.string.inspector_trait_temper,
    Trait.FERTILITY to R.string.inspector_trait_fertility,
)

private val TOLERANCES = mapOf(
    Tol.WARMTH_MIN to R.string.inspector_tolerance_warmth_min,
    Tol.WARMTH_MAX to R.string.inspector_tolerance_warmth_max,
    Tol.OXYGEN_MIN to R.string.inspector_tolerance_oxygen_min,
    Tol.POISON_MAX to R.string.inspector_tolerance_poison_max,
    Tol.SALT_MAX to R.string.inspector_tolerance_salt_max,
)

private val GOODS = Good.entries.associateWith { good ->
    InspectorKeys.labels.getValue("stock" + key(good).replaceFirstChar(Char::uppercaseChar))
}

private fun key(entry: Enum<*>): String = entry.name.split('_')
    .joinToString("") { word -> word.lowercase().replaceFirstChar(Char::uppercaseChar) }
    .replaceFirstChar(Char::lowercaseChar)

private const val PERCENT = 100f
private val PERCENTS = 0f..PERCENT
private val TENS = 0f..10f

/** A number for a text box, which the player may keep as it is. */
private fun written(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else String.format(Locale.ROOT, "%.1f", value)

/** Where a person or animal is, as a column and a row from 0. */
private fun position(tile: TileIndex, side: Int): List<Field> = listOf(
    Field.Text("x", R.string.inspector_field_x, (tile % side).toString(), numeric = true),
    Field.Text("y", R.string.inspector_field_y, (tile / side).toString(), numeric = true),
)

private fun Edits.tile(old: TileIndex, side: Int): TileIndex? {
    val x = whole("x")
    val y = whole("y")
    if (x == null && y == null) return null
    val column = x ?: (old % side)
    val row = y ?: (old / side)
    if (column !in 0 until side || row !in 0 until side) throw BadNumber()
    return row * side + column
}

private fun <K : Enum<K>> Edits.map(entries: List<K>, prefix: String, scale: Float = 1f): Map<K, Float> =
    entries.mapNotNull { entry -> amount(prefix + entry.name)?.let { entry to it / scale } }.toMap()

/** Every field of `EditHuman` (spec 8.1). Null if there is nobody with this id. */
internal fun humanForm(s: SimState, id: Int): Form? {
    val h = s.humans
    val slot = h.slotOf(id)
    if (slot < 0) return null
    val side = s.world.side
    val tile = h.tile[slot]
    val age = (s.tick - h.bornTick[slot]).toFloat() / Limits.DAYS_PER_YEAR
    val fields = ArrayList<Field>()
    fields += Field.Text("name", R.string.inspector_field_name, h.name[slot].orEmpty())
    fields += position(tile, side)
    fields += Field.Text("age", R.string.inspector_field_age_years, written(age), numeric = true)
    val maxAge = h.maxAgeYears[slot]
    fields += Field.Amount("maxAge", R.string.inspector_field_max_age, maxAge, Limits.MAX_AGE_LOW..Limits.MAX_AGE_HIGH)
    fields += Field.Amount("health", R.string.inspector_label_health, h.health[slot], PERCENTS)
    fields += Field.Amount("wound", R.string.inspector_label_wound, h.wound[slot], PERCENTS)
    for (need in Need.entries) {
        val value = h.needs[slot * Need.entries.size + need.ordinal]
        fields += Field.Amount("need" + need.name, NEEDS.getValue(need), value, PERCENTS)
    }
    for (trait in Trait.entries) {
        val value = h.traits[slot * Trait.entries.size + trait.ordinal] * PERCENT
        fields += Field.Amount("trait" + trait.name, TRAITS.getValue(trait), value, PERCENTS)
    }
    for (tol in Tol.entries) {
        val value = h.tolerance[slot * Tol.entries.size + tol.ordinal]
        fields += Field.Amount("tol" + tol.name, TOLERANCES.getValue(tol), value, TENS)
    }
    return Form(R.string.inspector_form_person, fields) {
        val patch = HumanPatch(
            name = text("name"),
            tile = tile(tile, side),
            health = amount("health"),
            needs = map(Need.entries, "need"),
            traits = map(Trait.entries, "trait", PERCENT),
            tolerance = map(Tol.entries, "tol"),
            maxAgeYears = amount("maxAge"),
            ageYears = number("age"),
            wound = amount("wound"),
        )
        Command.EditHuman(id, patch).takeIf {
            patch.name != null || patch.tile != null || patch.health != null || patch.maxAgeYears != null || patch.ageYears != null ||
                patch.wound != null || patch.needs.isNotEmpty() || patch.traits.isNotEmpty() || patch.tolerance.isNotEmpty()
        }
    }
}

/** Every field of `EditAnimal`. */
internal fun animalForm(s: SimState, id: Int): Form? {
    val animals = s.animals
    val slot = animals.slotOf(id)
    if (slot < 0) return null
    val side = s.world.side
    val tile = animals.tile[slot]
    val owner = animals.owner[slot]
    val fields = ArrayList<Field>()
    fields += Field.Amount("health", R.string.inspector_label_health, animals.health[slot], PERCENTS)
    fields += Field.Amount("energy", R.string.inspector_label_energy, animals.energy[slot], PERCENTS)
    fields += Field.Text("age", R.string.inspector_field_age_days, (s.tick - animals.bornTick[slot]).toString(), numeric = true)
    fields += position(tile, side)
    val owners = listOf(Option(-1, R.string.inspector_owner_wild)) + s.settlements.map { Option(it.id, name = it.name) }
    fields += Field.Pick("owner", R.string.inspector_field_owner, owners, owner)
    for (tol in Tol.entries) {
        val value = animals.tolerance[slot * Tol.entries.size + tol.ordinal]
        fields += Field.Amount("tol" + tol.name, TOLERANCES.getValue(tol), value, TENS)
    }
    return Form(R.string.inspector_form_animal, fields) {
        val patch = AnimalPatch(
            health = amount("health"),
            energy = amount("energy"),
            ageDays = whole("age"),
            tile = tile(tile, side),
            tameOwner = pick("owner"),
            tolerance = map(Tol.entries, "tol"),
        )
        Command.EditAnimal(id, patch).takeIf {
            patch.health != null || patch.energy != null || patch.ageDays != null || patch.tile != null || patch.tameOwner != null ||
                patch.tolerance.isNotEmpty()
        }
    }
}

/** Every field of `EditSettlement`: name, each good in store and order. */
internal fun settlementForm(s: SimState, id: Int): Form? {
    val town = s.settlement(id) ?: return null
    val fields = ArrayList<Field>()
    fields += Field.Text("name", R.string.inspector_field_name, town.name)
    fields += Field.Amount("order", R.string.inspector_field_order, town.order, PERCENTS)
    for (good in Good.entries) {
        val stored = written(town.stock[good.ordinal])
        fields += Field.Text("good" + good.name, R.string.inspector_field_stock, stored, numeric = true, arg = GOODS.getValue(good))
    }
    return Form(R.string.inspector_form_settlement, fields) {
        val stock = Good.entries.mapNotNull { good -> number("good" + good.name)?.let { good to it } }.toMap()
        val patch = SettlementPatch(text("name"), stock, amount("order"))
        Command.EditSettlement(id, patch).takeIf { patch.name != null || patch.order != null || stock.isNotEmpty() }
    }
}

/** Every field of `EditWater`, for the body of water on this tile. */
internal fun waterForm(s: SimState, tile: TileIndex): Form? {
    val body = s.world.body(s.world.water[tile].toInt() and 0xFF) ?: return null
    val id = body.id
    val name = body.name
    val kind = body.kind
    val emptyDays = body.emptyDays
    val values = floatArrayOf(body.salt, body.poison, body.acid, body.nourishment)
    val kinds = WaterKind.entries.map { Option(it.ordinal, InspectorKeys.flows.getValue(key(it))) }
    val fields = listOf(
        Field.Text("name", R.string.inspector_field_name, name),
        Field.Pick("kind", R.string.inspector_field_kind, kinds, kind.ordinal),
        Field.Amount("salt", R.string.inspector_label_salt, values[0], TENS),
        Field.Amount("poison", R.string.inspector_label_poison, values[1], TENS),
        Field.Amount("acid", R.string.inspector_label_acid, values[2], TENS),
        Field.Amount("nourishment", R.string.inspector_label_nourishment, values[3], TENS),
    )
    return Form(R.string.inspector_edit_water, fields, again = { waterForm(it, tile) }) {
        val changed = text("name") != null || pick("kind") != null ||
            listOf("salt", "poison", "acid", "nourishment").any { amount(it) != null }
        if (!changed) {
            null
        } else {
            Command.EditWater(
                WaterBody(
                    id,
                    text("name") ?: name,
                    WaterKind.entries[pickNow("kind")],
                    amountNow("salt"),
                    amountNow("poison"),
                    amountNow("acid"),
                    amountNow("nourishment"),
                    emptyDays,
                ),
            )
        }
    }
}

/** Every field of `EditSite`. */
internal fun siteForm(s: SimState, tile: TileIndex): Form {
    val type = s.world.siteType[tile].toInt()
    val none = type == SiteType.NONE.ordinal
    val types = SiteType.entries.map { Option(it.ordinal, InspectorKeys.sites.getValue(key(it))) }
    // A new building starts whole
    val fields = listOf(
        Field.Pick("type", R.string.inspector_label_site, types, type),
        Field.Amount("level", R.string.inspector_label_level, if (none) 1f else s.world.siteLevel[tile].toFloat(), TENS, whole = true),
        Field.Amount(
            "condition",
            R.string.inspector_label_condition,
            if (none) PERCENT else s.world.siteCondition[tile].toFloat(),
            PERCENTS,
            whole = true,
        ),
    )
    return Form(R.string.inspector_edit_site, fields, again = { siteForm(it, tile) }) {
        val changed = pick("type") != null || (pickNow("type") != 0 && (amount("level") != null || amount("condition") != null))
        if (!changed) {
            null
        } else {
            Command.EditSite(tile, SiteType.entries[pickNow("type")], amountNow("level").toInt(), amountNow("condition").toInt())
        }
    }
}

/**
 * `EditTile`, shown only with the tile editing setting. With "hold", the command carries the values that are held already too,
 * because a new hold takes the place of the old one.
 */
internal fun groundForm(s: SimState, tile: TileIndex): Form {
    val w = s.world
    val held = w.holds.firstOrNull { it.tile == tile }
    val now = mapOf(
        "moisture" to (w.moisture[tile].toInt() and 0xFF),
        "fatigue" to (w.fatigue[tile].toInt() and 0xFF),
        "pollution" to (w.taint[tile].toInt() and 0xFF),
    )
    val kept = mapOf("moisture" to held?.moisture, "fatigue" to held?.fatigue, "pollution" to held?.taint)
    val labels = mapOf(
        "moisture" to R.string.inspector_label_moisture,
        "fatigue" to R.string.inspector_label_fatigue,
        "pollution" to R.string.inspector_label_pollution,
    )
    val fields = now.map { (id, value) -> Field.Amount(id, labels.getValue(id), value.toFloat(), PERCENTS, whole = true) } +
        Field.Check("hold", R.string.inspector_field_hold, held != null)
    return Form(R.string.inspector_edit_ground, fields) {
        val hold = checkNow("hold")
        val switched = check("hold") != null
        val changed = now.keys.associateWith { amount(it)?.toInt() }
        val values = when {
            !hold -> changed

            // Newly held with nothing changed: the tile as it is
            held == null && changed.values.all { it == null } -> now

            else -> now.keys.associateWith { changed[it] ?: kept[it] }
        }
        if (!switched && changed.values.all { it == null }) {
            null
        } else {
            Command.EditTile(tile, values["moisture"], values["fatigue"], values["pollution"], hold)
        }
    }
}
