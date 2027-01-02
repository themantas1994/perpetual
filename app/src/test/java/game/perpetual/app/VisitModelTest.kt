package game.perpetual.app

import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.fixtures.makeHuman
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** What is opened from a list is shown on the map too (spec 10.1). */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitModelTest {
    private val session = FakeSession()

    @BeforeEach
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun reset() = Dispatchers.resetMain()

    @Test
    fun `who is opened is in the middle of the map, and nobody else is followed any more`() {
        val ona = session.state.makeHuman { tile[it] = 77 }
        val ari = session.state.makeHuman { tile[it] = 130 }
        val visit = VisitModel(session)
        visit.follower.follow(ari)

        visit.open(session, Ref.Human(ona))

        assertEquals("select ${Ref.Human(ona)}", session.calls.last())
        assertEquals(77, visit.camera.centre)
        assertEquals(-1, visit.follower.followed)
    }

    @Test
    fun `opening whoever is followed goes on following them`() {
        val ona = session.state.makeHuman { tile[it] = 77 }
        val visit = VisitModel(session)
        visit.follower.follow(ona)

        visit.open(session, Ref.Human(ona))

        assertEquals(ona, visit.follower.followed)
    }

    @Test
    fun `a settlement is shown, and what is gone leaves the map where it is`() {
        session.state.settlements += Settlement(9, "Ford", 50, 0, -1, 0, 0, FloatArray(40), false, 0f, 0f)
        val visit = VisitModel(session)
        visit.open(session, Ref.Settlement(9))
        assertEquals(50, visit.camera.centre)

        visit.open(session, Ref.Human(12345))
        visit.open(session, Ref.Soul(3))

        assertEquals(50, visit.camera.centre)
    }
}
