package game.perpetual.app

import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The build and the fakes that the screens are tested with. */
class SetupTest {
    @Test
    fun `version 0_1_0 has code 100`() {
        assertEquals("0.1.0", BuildConfig.VERSION_NAME)
        assertEquals(100, BuildConfig.VERSION_CODE)
        assertEquals("game.perpetual.app", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun `a screen can be tested with a fake session and settings`() = runTest {
        val session = FakeSession()
        val settings = FakeSettings()
        session.result = CommandResult.Refused(Refusal.UNKNOWN_BODY)
        val results = ArrayList<CommandResult>()

        session.setSpeed(Speed.WEEK)
        session.send(Command.UndoPaint) { results += it }
        settings.update { it.copy(tileEditing = true) }

        assertEquals(Speed.WEEK, session.status.value.speed)
        assertEquals(listOf<Command>(Command.UndoPaint), session.sent)
        assertEquals(listOf(CommandResult.Refused(Refusal.UNKNOWN_BODY)), results)
        assertEquals(listOf("Loam"), session.query { s, _ -> s.world.materials.map { it.name } })
        assertEquals(true, settings.current.value.tileEditing)
    }
}
