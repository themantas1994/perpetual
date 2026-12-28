package game.perpetual.app.ui

import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CommandSenderTest {
    private val session = FakeSession()
    private val sender = CommandSender(session)

    @Test
    fun `only the refusal that is expected goes unsaid`() {
        session.result = CommandResult.Refused(Refusal.WRONG_HABITAT)
        sender.sendExpecting(Command.UndoPaint, Refusal.WRONG_HABITAT)
        assertNull(sender.message)
        session.result = CommandResult.Refused(Refusal.UNKNOWN_SPECIES)
        sender.sendExpecting(Command.UndoPaint, Refusal.WRONG_HABITAT)
        assertEquals(refusalText(Refusal.UNKNOWN_SPECIES), sender.message)
    }
}
