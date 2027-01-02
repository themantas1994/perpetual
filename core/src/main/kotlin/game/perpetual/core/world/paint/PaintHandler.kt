package game.perpetual.core.world

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.nature.setPlants

/**
 * Painting land, water and plants, and the laws of water, air and materials (spec 8.1). The list of strokes that can be undone is the
 * one thing kept outside the state; it is lost when a world is loaded.
 */
class PaintHandler : CommandHandler {
    private val history = ArrayDeque<Stroke>()
    private var historyOf: SimState? = null

    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? {
        if (historyOf !== state) {
            history.clear()
            historyOf = state
        }
        return when (command) {
            is Command.Paint -> paint(state, command, ctx)
            is Command.PaintWater -> paintWater(state, command, ctx)
            is Command.SetPlants -> paintPlants(state, command, ctx)
            is Command.CreateWater -> createWater(state, command.body)
            is Command.EditWater -> editWater(state, command.body)
            is Command.SetAir -> setAir(state, command.patch)
            is Command.DefineMaterial -> defineMaterial(state, command.material)
            Command.UndoPaint -> undo(state, ctx)
            else -> null
        }
    }

    private fun paint(state: SimState, command: Command.Paint, ctx: SimContext): CommandResult {
        val world = state.world
        if (command.material !in world.materials.indices) return refused(Refusal.UNKNOWN_MATERIAL)
        checkTiles(state, command.tiles)?.let { return it }
        remember(Stroke(state, command.tiles))
        for (t in command.tiles) {
            if (world.water[t] != 0.toByte()) removeWaterPlants(state, t)
            world.material[t] = command.material.toByte()
            world.water[t] = 0
            world.mined[t] = 0
            removeSite(state, t)
        }
        ctx.resources.rebuildNear(state, command.tiles)
        return CommandResult.Ok()
    }

    private fun paintWater(state: SimState, command: Command.PaintWater, ctx: SimContext): CommandResult {
        val world = state.world
        val body = world.body(command.body)
        if (command.body != 0 && body == null) return refused(Refusal.UNKNOWN_BODY)
        checkTiles(state, command.tiles)?.let { return it }
        remember(Stroke(state, command.tiles))
        val turned = BooleanArray(world.tiles)
        for (t in command.tiles) {
            val wasWater = world.water[t] != 0.toByte()
            if (body == null) {
                if (!wasWater) continue
                removeWaterPlants(state, t)
                if (world.siteType[t].toInt() == SiteType.BRIDGE.ordinal) removeSite(state, t)
            } else if (!wasWater) {
                turned[t] = true
                for (species in state.plantSpecies) if (species.habitat != Habitat.WATER) state.plants[plant(t, species.id)] = 0
                removeSite(state, t)
                world.fireDays[t] = 0
                world.litByPerson[t] = 0
            }
            world.water[t] = command.body.toByte()
        }
        body?.emptyDays = 0
        putAshore(state, turned)
        ctx.resources.rebuildNear(state, command.tiles)
        return CommandResult.Ok()
    }

    /** The rule itself is nature's; the note of what grew there before is only kept if it was followed. */
    private fun paintPlants(state: SimState, command: Command.SetPlants, ctx: SimContext): CommandResult {
        checkTiles(state, command.tiles)?.let { return it }
        val before = Stroke(state, command.tiles, plantsOnly = true)
        val result = setPlants(state, command)
        if (result is CommandResult.Ok) {
            remember(before)
            ctx.resources.rebuildNear(state, command.tiles)
        }
        return result
    }

    private fun createWater(state: SimState, given: WaterBody): CommandResult {
        val id = freeBodyId(state) ?: return refused(Refusal.LIMIT_REACHED)
        if (!inRange(given.salt, given.poison, given.acid, given.nourishment)) return refused(Refusal.VALUE_OUT_OF_RANGE)
        addBody(state, WaterBody(id, given.name, given.kind, given.salt, given.poison, given.acid, given.nourishment))
        return CommandResult.Ok(id)
    }

    private fun editWater(state: SimState, given: WaterBody): CommandResult {
        val body = state.world.body(given.id) ?: return refused(Refusal.UNKNOWN_BODY)
        if (!inRange(given.salt, given.poison, given.acid, given.nourishment)) return refused(Refusal.VALUE_OUT_OF_RANGE)
        body.name = given.name
        body.kind = given.kind
        body.salt = given.salt
        body.poison = given.poison
        body.acid = given.acid
        body.nourishment = given.nourishment
        return CommandResult.Ok()
    }

    private fun setAir(state: SimState, patch: AirPatch): CommandResult {
        val given = listOfNotNull(patch.oxygen, patch.carbonDioxide, patch.poison, patch.warmth, patch.rain)
        if (!inRange(*given.toFloatArray())) return refused(Refusal.VALUE_OUT_OF_RANGE)
        val world = state.world
        world.air = world.air.with(patch)
        world.airBase = world.airBase.with(patch)
        return CommandResult.Ok()
    }

    private fun Air.with(patch: AirPatch) = Air(
        oxygen = patch.oxygen ?: oxygen,
        carbonDioxide = patch.carbonDioxide ?: carbonDioxide,
        poison = patch.poison ?: poison,
        warmth = patch.warmth ?: warmth,
        rain = patch.rain ?: rain,
    )

    private fun defineMaterial(state: SimState, given: Material): CommandResult {
        val materials = state.world.materials
        val isNew = given.id == -1
        if (isNew && materials.size >= Limits.MAX_MATERIALS) return refused(Refusal.LIMIT_REACHED)
        if (!isNew && given.id !in materials.indices) return refused(Refusal.VALUE_OUT_OF_RANGE)
        val values = floatArrayOf(given.hardness, given.edge, given.fertility, given.poison, given.fuel)
        if (given.deposits.size != Deposit.entries.size || !inRange(*values) || !inRange(*given.deposits)) {
            return refused(Refusal.VALUE_OUT_OF_RANGE)
        }
        val name = given.name.trim()
        if (name.isEmpty()) return refused(Refusal.NAME_EMPTY)
        if (materials.any { it.id != given.id && it.name.equals(name, ignoreCase = true) }) return refused(Refusal.NAME_TAKEN)

        val colour = given.colour or 0xFF000000.toInt()
        if (isNew) {
            val id = materials.size
            materials += Material(id, name, colour, values[0], values[1], values[2], values[3], values[4], given.deposits.copyOf())
            return CommandResult.Ok(id)
        }
        val material = materials[given.id]
        material.name = name
        material.colour = colour
        material.hardness = given.hardness
        material.edge = given.edge
        material.fertility = given.fertility
        material.poison = given.poison
        material.fuel = given.fuel
        given.deposits.copyInto(material.deposits)
        return CommandResult.Ok()
    }

    private fun undo(state: SimState, ctx: SimContext): CommandResult {
        val stroke = history.removeLastOrNull() ?: return refused(Refusal.NOTHING_TO_UNDO)
        putAshore(state, stroke.restore(state, history))
        ctx.resources.rebuildNear(state, stroke.tiles)
        return CommandResult.Ok()
    }

    private fun remember(stroke: Stroke) {
        history.addLast(stroke)
        if (history.size > UNDO_STROKES) history.removeFirst()
    }

    private fun checkTiles(state: SimState, tiles: IntArray): CommandResult? = when {
        tiles.any { it < 0 || it >= state.world.tiles } -> refused(Refusal.OUT_OF_MAP)
        tiles.isEmpty() -> refused(Refusal.EMPTY_SELECTION)
        else -> null
    }

    private fun removeSite(state: SimState, t: Int) {
        val world = state.world
        if (world.siteType[t] == 0.toByte()) return
        world.siteType[t] = 0
        world.siteLevel[t] = 0
        world.siteCondition[t] = 0
        world.tended[t] = 0
    }

    private fun removeWaterPlants(state: SimState, t: Int) {
        for (species in state.plantSpecies) if (species.habitat == Habitat.WATER) state.plants[plant(t, species.id)] = 0
    }

    private fun plant(t: Int, species: Int) = t * Limits.MAX_PLANT_SPECIES + species

    private fun inRange(vararg values: Float) = values.all { it in 0f..10f }

    private fun refused(reason: Refusal) = CommandResult.Refused(reason)

    private companion object {
        const val UNDO_STROKES = 20
    }
}
