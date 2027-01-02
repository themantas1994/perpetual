package game.perpetual.app.ui

import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CommandSenderTest {
    private val session = FakeSession()
    private val sender = CommandSender(session)

    @Test
    fun `a refusal is said until it is dismissed, and only what was done counts as a change`() {
        val made = ArrayList<Int>()
        session.result = CommandResult.Refused(Refusal.WRONG_HABITAT)
        sender.send(Command.UndoPaint) { made += it }
        assertEquals(listOf(refusalText(Refusal.WRONG_HABITAT), 0), listOf(sender.message, sender.changes))
        sender.dismiss()
        session.result = CommandResult.Ok(7)
        sender.send(Command.UndoPaint) { made += it }
        assertEquals(listOf(null, 1), listOf(sender.message, sender.changes))
        assertEquals(listOf(7), made)
    }
}
