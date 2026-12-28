package game.perpetual.core.world

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandHandler
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState

class PaintHandler : CommandHandler {
    override fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult? = TODO("A4")
}
