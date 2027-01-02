package game.perpetual.app.screens.world.tools

import game.perpetual.app.fake.FakeSession
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.Sex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ToolStateTest {
    private val session = FakeSession()
    private val sender = CommandSender(session)

    @Test
    fun `a tap places the chosen person`() {
        val state = PlaceState().apply {
            sex = Sex.M
            age = 33
            perpetual = true
        }
        peopleTool(state).onTap(12, sender)
        val c = session.sent.single() as Command.PlaceHuman
        assertEquals(listOf(12, Sex.M, 33f, true), listOf(c.tile, c.sex, c.ageYears, c.perpetual))
    }

    @Test
    fun `a tap brings the disaster, and a world-wide one waits for an answer`() {
        val state = EventState().apply {
            kind = DisasterKind.FIRE
            radius = 7
        }
        eventsTool(state).onTap(40, sender)
        val c = session.sent.single() as Command.Disaster
        assertEquals(listOf(DisasterKind.FIRE, 40, 7), listOf(c.kind, c.tile, c.radius))

        state.kind = DisasterKind.DROUGHT
        eventsTool(state).onTap(41, sender)
        assertEquals(1, session.sent.size)
        assertEquals(41, state.asked)
    }
}
