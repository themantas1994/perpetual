package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

/**
 * The player's commands about people, souls, records, sites, tiles, settlements and disasters (spec 8.1). The rest belong to
 * `PaintHandler` and `NatureHandler`. A command looks at everything it was given before it changes anything, so one that is
 * refused leaves no trace.
 */
class GodHandler internal constructor(private val parts: GodParts) : CommandHandler {
    constructor() : this(BuiltGodParts)

    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = when (command) {
        is Command.PlaceHuman -> placeHuman(state, command, ctx)
        is Command.EditHuman -> editHuman(state, command.id, command.patch)
        is Command.GrantNode -> grantNode(state, command, ctx, parts)
        is Command.ForgetNode -> forgetNode(state, command, parts)
        is Command.EditMemory -> editMemory(state, command)
        is Command.Heal -> heal(state, command.id)
        is Command.Kill -> killPerson(state, command.id, ctx)
        is Command.SetPerpetual -> changeSoul(state, command, ctx)
        is Command.RemoveSoul -> removeSoul(state, command.soul)
        is Command.RemoveRecord -> removeRecord(state, command.id, ctx)
        is Command.EditSite -> editSite(state, command, ctx)
        is Command.EditTile -> editTile(state, command, ctx)
        is Command.EditSettlement -> editSettlement(state, command.id, command.patch, ctx)
        is Command.Disaster -> disaster(state, command, ctx)
        else -> null
    }
}

internal fun refused(reason: Refusal) = CommandResult.Refused(reason)
