package game.perpetual.core.nature

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimState

/** The species that stands for all of them when plants are erased. */
private const val EVERY_PLANT = -1

/**
 * Sets the biomass of a species on those of the tiles that suit it and skips the others; 0 clears it, also where it no longer
 * belongs. Species -1 with biomass 0 clears every plant. `PaintHandler` calls it, keeps what
 * undo needs and has the resource index look at the tiles again.
 */
internal fun setPlants(s: SimState, c: Command.SetPlants): CommandResult {
    val species = s.plantSpecies.firstOrNull { it.id == c.species }
    val erase = c.species == EVERY_PLANT && c.biomass == 0
    if (species == null && !erase) return CommandResult.Refused(Refusal.UNKNOWN_SPECIES)
    if (c.biomass !in 0..100) return CommandResult.Refused(Refusal.VALUE_OUT_OF_RANGE)
    if (c.tiles.any { it !in 0 until s.world.tiles }) return CommandResult.Refused(Refusal.OUT_OF_MAP)
    if (c.tiles.isEmpty()) return CommandResult.Refused(Refusal.EMPTY_SELECTION)

    if (species == null) {
        for (t in c.tiles) s.plants.fill(0, t * Limits.MAX_PLANT_SPECIES, (t + 1) * Limits.MAX_PLANT_SPECIES)
        return CommandResult.Ok()
    }
    var any = false
    for (t in c.tiles) {
        val at = t * Limits.MAX_PLANT_SPECIES + species.id
        if (suits(s, species.habitat, t) || (c.biomass == 0 && s.plants[at] > 0)) {
            s.plants[at] = c.biomass.toByte()
            any = true
        }
    }
    return if (any) CommandResult.Ok() else CommandResult.Refused(Refusal.WRONG_HABITAT)
}
