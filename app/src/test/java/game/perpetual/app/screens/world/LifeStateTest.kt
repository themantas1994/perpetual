package game.perpetual.app.screens.world

import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.screens.world.tools.LifeState
import game.perpetual.app.screens.world.tools.lifeTool
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.Command
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LifeStateTest {
    @Test
    fun `a tap places the chosen animals, and says so when none is chosen`() {
        val state = LifeState()
        val sender = CommandSender(FakeSession())
        val sent = (sender.session as FakeSession).sent
        lifeTool(state).onTap(77, sender)
        assertEquals(0 to R.string.world_choose_animal, sent.size to sender.message)

        state.species = 3
        state.count = 25
        lifeTool(state).onTap(77, sender)
        val c = sent.single() as Command.SpawnAnimals
        assertEquals(listOf(3, 77, 25), listOf(c.species, c.tile, c.count))
    }
}
