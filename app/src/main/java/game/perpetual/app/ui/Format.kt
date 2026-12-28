package game.perpetual.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import game.perpetual.app.R
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Tick
import game.perpetual.core.save.SaveError

/** The first year of a world is year 1. */
fun yearOf(tick: Tick): Int = tick / Limits.DAYS_PER_YEAR + 1

/** The seasons of the north half. */
enum class Season { SPRING, SUMMER, AUTUMN, WINTER }

// Spring begins where the season's warmth of spec 2.4 crosses zero going up
private const val SPRING_DAY = 80

fun seasonOf(tick: Tick): Season {
    val day = Math.floorMod(tick % Limits.DAYS_PER_YEAR - SPRING_DAY, Limits.DAYS_PER_YEAR)
    return Season.entries[day * Season.entries.size / Limits.DAYS_PER_YEAR]
}

private const val SLUG_LENGTH = 40

/**
 * The slot of a world, from its name and seed. The `w-` keeps it apart from the reserved `auto` slots, and the hash keeps two names
 * without a Latin letter apart.
 */
fun slotFor(name: String, seed: Long): String {
    val slug = name.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("")
        .split('-').filter(String::isNotEmpty).joinToString("-").take(SLUG_LENGTH)
    val mark = java.lang.Long.toString(seed, 36).replace('-', 'n') + "-" + Integer.toUnsignedString(name.hashCode(), 36)
    return listOf("w", slug, mark).filter(String::isNotEmpty).joinToString("-")
}

/** [name], or [name] with a number, so that a new world does not take the slot of a saved one. */
fun uniqueName(name: String, seed: Long, saves: List<SaveSlot>): String {
    val taken = saves.mapTo(mutableSetOf()) { it.slot }
    return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { slotFor(it, seed) !in taken }
}

/** A slot for a world that came from a file, which keeps its name: one that no saved world has. */
fun freeSlot(name: String, seed: Long, saves: List<SaveSlot>): String {
    val taken = saves.mapTo(mutableSetOf()) { it.slot }
    val own = slotFor(name, seed)
    return generateSequence(1) { it + 1 }.map { if (it == 1) own else "$own-$it" }.first { it !in taken }
}

private fun isAutosave(slot: String) = slot == "auto" || slot.startsWith("auto-")

/** The newest autosave of the world with this name and seed, or null. [saves] are the newest first. */
fun autosaveOf(name: String, seed: Long, saves: List<SaveSlot>): SaveSlot? =
    saves.firstOrNull { isAutosave(it.slot) && it.header?.name == name && it.header?.seed == seed }

/** Where the world in [save] is saved to by hand: its own slot, also when it was opened from an autosave. */
fun homeSlot(save: SaveSlot, saves: List<SaveSlot>): String {
    val header = save.header
    if (!isAutosave(save.slot) || header == null) return save.slot
    val own = saves.firstOrNull { !isAutosave(it.slot) && it.header?.name == header.name && it.header?.seed == header.seed }
    return own?.slot ?: slotFor(header.name, header.seed)
}

@StringRes
fun refusalText(reason: Refusal): Int = when (reason) {
    Refusal.UNKNOWN_MATERIAL -> R.string.world_refused_unknown_material
    Refusal.UNKNOWN_BODY -> R.string.world_refused_unknown_body
    Refusal.UNKNOWN_SPECIES -> R.string.world_refused_unknown_species
    Refusal.UNKNOWN_NODE -> R.string.world_refused_unknown_node
    Refusal.NOT_FOUND -> R.string.world_refused_not_found
    Refusal.OUT_OF_MAP -> R.string.world_refused_out_of_map
    Refusal.EMPTY_SELECTION -> R.string.world_refused_empty_selection
    Refusal.LIMIT_REACHED -> R.string.world_refused_limit_reached
    Refusal.HUMAN_LIMIT -> R.string.world_refused_human_limit
    Refusal.ANIMAL_LIMIT -> R.string.world_refused_animal_limit
    Refusal.VALUE_OUT_OF_RANGE -> R.string.world_refused_value_out_of_range
    Refusal.NAME_TAKEN -> R.string.world_refused_name_taken
    Refusal.NAME_EMPTY -> R.string.world_refused_name_empty
    Refusal.NO_FOOD_GIVEN -> R.string.world_refused_no_food_given
    Refusal.WRONG_HABITAT -> R.string.world_refused_wrong_habitat
    Refusal.ON_WATER -> R.string.world_refused_on_water
    Refusal.ALREADY_KNOWN -> R.string.world_refused_already_known
    Refusal.NOT_KNOWN -> R.string.world_refused_not_known
    Refusal.ALREADY_SET -> R.string.world_refused_already_set
    Refusal.SOUL_NOT_WAITING -> R.string.world_refused_soul_not_waiting
    Refusal.NOTHING_TO_AFFECT -> R.string.world_refused_nothing_to_affect
    Refusal.NO_OXYGEN_FOR_FIRE -> R.string.world_refused_no_oxygen_for_fire
    Refusal.NOTHING_TO_UNDO -> R.string.world_refused_nothing_to_undo
}

private const val BYTES_PER_MB = 1_000_000L

/** Why a save failed and, if it is known, how much room it needs. */
@Composable
fun saveFailureText(failure: SaveOutcome.Failed): String {
    val reason = stringResource(saveErrorText(failure.reason))
    if (failure.bytesNeeded <= 0) return reason
    return reason + "\n" + stringResource(R.string.world_space_needed, (failure.bytesNeeded + BYTES_PER_MB - 1) / BYTES_PER_MB)
}

@StringRes
fun saveErrorText(reason: SaveError): Int = when (reason) {
    SaveError.NOT_A_SAVE -> R.string.world_save_error_not_a_save
    SaveError.TOO_NEW -> R.string.world_save_error_too_new
    SaveError.DAMAGED -> R.string.world_save_error_damaged
    SaveError.TOO_LARGE -> R.string.world_save_error_too_large
    SaveError.IO -> R.string.world_save_error_io
}
