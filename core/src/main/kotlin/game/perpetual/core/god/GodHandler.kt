package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

class GodHandler : CommandHandler {
    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = TODO("B13")
}
