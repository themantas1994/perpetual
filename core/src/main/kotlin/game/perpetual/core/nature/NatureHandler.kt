package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalPatch
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Tol

/** What the player does to plants and animals (spec 8.1). */
class NatureHandler : CommandHandler {
    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = when (command) {
        is Command.DefinePlant -> definePlant(state, command.species)

        is Command.DefineAnimal -> defineAnimal(state, command.species)

        is Command.SpawnAnimals -> spawn(state, command, ctx)

        is Command.EditAnimal -> edit(state, command.id, command.patch)

        is Command.RemoveAnimal -> remove(state, command.id)

        is Command.SetPlants -> setPlants(state, command).also {
            if (it is CommandResult.Ok) ctx.resources.rebuildNear(state, command.tiles)
        }

        else -> null
    }

    private fun definePlant(state: SimState, given: PlantSpecies): CommandResult {
        val all = state.plantSpecies
        checkId(given.id, all.size, Limits.MAX_PLANT_SPECIES)?.let { return it }
        val inRange = inRange(given.growth, given.woody, given.fibre, given.edible, given.sap) && given.growth > 0
        if (!inRange || !isTolerance(given.tolerance)) return refused(Refusal.VALUE_OUT_OF_RANGE)
        val name = given.name.trim()
        if (name.isEmpty()) return refused(Refusal.NAME_EMPTY)
        if (all.any { it.id != given.id && it.name.equals(name, ignoreCase = true) }) return refused(Refusal.NAME_TAKEN)

        val colour = opaque(given.colour)
        if (given.id == NEW) {
            all += PlantSpecies(
                all.size, name, colour, given.growth, given.woody, given.fibre, given.edible, given.sap, given.habitat,
                given.tolerance.copyOf(),
            )
            return CommandResult.Ok(all.size - 1)
        }
        val species = all[given.id]
        species.name = name
        species.colour = colour
        species.growth = given.growth
        species.woody = given.woody
        species.fibre = given.fibre
        species.edible = given.edible
        species.sap = given.sap
        species.habitat = given.habitat
        given.tolerance.copyInto(species.tolerance)
        return CommandResult.Ok()
    }

    private fun defineAnimal(state: SimState, given: AnimalSpecies): CommandResult {
        val all = state.animalSpecies
        checkId(given.id, all.size, Limits.MAX_ANIMAL_SPECIES)?.let { return it }
        if (!isAnimal(state, given)) return refused(Refusal.VALUE_OUT_OF_RANGE)
        if (given.eatsPlants.isEmpty() && given.eatsAnimals.isEmpty()) return refused(Refusal.NO_FOOD_GIVEN)
        val name = given.name.trim()
        if (name.isEmpty()) return refused(Refusal.NAME_EMPTY)
        if (all.any { it.id != given.id && it.name.equals(name, ignoreCase = true) }) return refused(Refusal.NAME_TAKEN)

        val colour = opaque(given.colour)
        if (given.id == NEW) {
            all += AnimalSpecies(
                all.size, name, colour, given.eatsPlants.copyOf(), given.eatsAnimals.copyOf(), given.size, given.temper, given.speed,
                given.litter, given.gestationDays, given.matureDays, given.lifespanDays, given.habitat, given.flies, given.capShare,
                given.tolerance.copyOf(),
            )
            return CommandResult.Ok(all.size - 1)
        }
        val species = all[given.id]
        shiftLiving(state, species, given)
        species.name = name
        species.colour = colour
        species.eatsPlants = given.eatsPlants.copyOf()
        species.eatsAnimals = given.eatsAnimals.copyOf()
        species.size = given.size
        species.temper = given.temper
        species.speed = given.speed
        species.litter = given.litter
        species.gestationDays = given.gestationDays
        species.matureDays = given.matureDays
        species.lifespanDays = given.lifespanDays
        species.habitat = given.habitat
        species.flies = given.flies
        species.capShare = given.capShare
        given.tolerance.copyInto(species.tolerance)
        return CommandResult.Ok()
    }

    private fun isAnimal(state: SimState, given: AnimalSpecies): Boolean {
        // A new species may eat its own kind only once it has an id
        val foodExists =
            given.eatsPlants.all { it in state.plantSpecies.indices } && given.eatsAnimals.all { it in state.animalSpecies.indices }
        return foodExists &&
            inRange(given.size, given.temper) &&
            given.speed in 0..MOST_SPEED &&
            given.litter in 1..MOST_LITTER &&
            given.gestationDays in 1..MOST_DAYS &&
            given.matureDays in 1..MOST_DAYS &&
            given.lifespanDays in 1..MOST_DAYS &&
            given.capShare in 0f..1f &&
            isTolerance(given.tolerance)
    }

    /** What each animal of the species, and its unborn young, has of its own stays as far from the species' value as it was (3.7). */
    private fun shiftLiving(state: SimState, species: AnimalSpecies, given: AnimalSpecies) {
        val animals = state.animals
        val temper = given.temper - species.temper
        for (slot in 0 until animals.count) {
            if (animals.species[slot].toInt() != species.id) continue
            animals.temper[slot] = (animals.temper[slot] + temper).coerceIn(0f, 10f)
            for (i in 0 until TOLERANCES) {
                val change = given.tolerance[i] - species.tolerance[i]
                val at = slot * TOLERANCES + i
                animals.tolerance[at] = (animals.tolerance[at] + change).coerceIn(0f, 10f)
                if (animals.dueTick[slot] >= 0) animals.unbornTolerance[at] = (animals.unbornTolerance[at] + change).coerceIn(0f, 10f)
            }
        }
    }

    private fun spawn(state: SimState, command: Command.SpawnAnimals, ctx: SimContext): CommandResult {
        val kind = state.animalSpecies.getOrNull(command.species) ?: return refused(Refusal.UNKNOWN_SPECIES)
        if (command.tile !in 0 until state.world.tiles) return refused(Refusal.OUT_OF_MAP)
        if (command.count !in 1..NatureRates.MOST_SPAWNED) return refused(Refusal.VALUE_OUT_OF_RANGE)
        if (!suits(state, kind.habitat, command.tile)) return refused(Refusal.WRONG_HABITAT)
        if (state.animals.count + command.count > Limits.MAX_ANIMALS) return refused(Refusal.ANIMAL_LIMIT)
        val rng = ctx.rng(Stream.GOD)
        repeat(command.count) {
            placeNear(state, rng, kind, command.tile, NatureRates.SPAWN_RADIUS, rng.chance(0.5f)) { suits(state, kind.habitat, it) }
        }
        return CommandResult.Ok()
    }

    private fun edit(state: SimState, id: Int, patch: AnimalPatch): CommandResult {
        val animals = state.animals
        val slot = animals.slotOf(id)
        if (slot < 0) return refused(Refusal.NOT_FOUND)
        val kind = state.animalSpecies[animals.species[slot].toInt()]
        val tolerance = animals.tolerance.copyOfRange(slot * TOLERANCES, (slot + 1) * TOLERANCES)
        for (which in Tol.entries) patch.tolerance[which]?.let { tolerance[which.ordinal] = it }
        val tile: TileIndex? = patch.tile
        val owner = patch.tameOwner
        when {
            patch.health?.let { it in 0f..100f } == false -> return refused(Refusal.VALUE_OUT_OF_RANGE)
            patch.energy?.let { it in 0f..100f } == false -> return refused(Refusal.VALUE_OUT_OF_RANGE)
            patch.ageDays?.let { it in 0..kind.lifespanDays } == false -> return refused(Refusal.VALUE_OUT_OF_RANGE)
            tile != null && tile !in 0 until state.world.tiles -> return refused(Refusal.VALUE_OUT_OF_RANGE)
            patch.tolerance.isNotEmpty() && !isTolerance(tolerance) -> return refused(Refusal.VALUE_OUT_OF_RANGE)
            tile != null && !canStand(state, kind, tile) -> return refused(Refusal.WRONG_HABITAT)
            owner != null && owner != WILD && state.settlement(owner) == null -> return refused(Refusal.NOT_FOUND)
        }
        patch.health?.let { animals.health[slot] = it }
        patch.energy?.let { animals.energy[slot] = it }
        patch.ageDays?.let { animals.bornTick[slot] = state.tick - it }
        tile?.let { animals.tile[slot] = it }
        owner?.let { animals.owner[slot] = it }
        tolerance.copyInto(animals.tolerance, slot * TOLERANCES)
        return CommandResult.Ok()
    }

    private fun remove(state: SimState, id: Int): CommandResult {
        val slot = state.animals.slotOf(id)
        if (slot < 0) return refused(Refusal.NOT_FOUND)
        state.animals.remove(slot)
        return CommandResult.Ok()
    }

    /** An id is the place in the list, or [NEW]. */
    private fun checkId(id: Int, size: Int, most: Int): CommandResult? = when {
        id == NEW && size >= most -> refused(Refusal.LIMIT_REACHED)
        id != NEW && id !in 0 until size -> refused(Refusal.VALUE_OUT_OF_RANGE)
        else -> null
    }

    private fun isTolerance(values: FloatArray) = values.size == TOLERANCES && inRange(*values) && values[WARMTH_MIN] <= values[WARMTH_MAX]

    private fun inRange(vararg values: Float) = values.all { it in 0f..10f }

    private fun opaque(colour: Int) = colour or 0xFF000000.toInt()

    private fun refused(reason: Refusal) = CommandResult.Refused(reason)

    private companion object {
        const val NEW = -1
        const val WILD = -1
        const val MOST_SPEED = 20
        const val MOST_LITTER = 20
        const val MOST_DAYS = 100_000
    }
}
