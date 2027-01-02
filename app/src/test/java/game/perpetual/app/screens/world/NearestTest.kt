package game.perpetual.app.screens.world

import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** "Nearest person" and "Nearest settlement" from the middle of the window (spec 10.11), on a map of side 16. */
class NearestTest {
    private fun at(x: Int, y: Int) = y * 16 + x

    @Test
    fun nobodyAndNoSettlement() {
        val s = makeState()
        assertEquals(null, nearestPerson(s, 0))
        assertEquals(null, nearestSettlement(s, 0))
    }

    @Test
    fun theNearestPersonWhereTheyStand() {
        val s = makeState()
        s.makeHuman { tile[it] = at(15, 15) }
        val near = s.makeHuman { tile[it] = at(6, 5) }
        // As far by the larger step, but further as the crow flies
        s.makeHuman { tile[it] = at(6, 6) }
        assertEquals(Place(Ref.Human(near), at(6, 5)), nearestPerson(s, at(5, 5)))
    }

    @Test
    fun theNearestSettlementAtItsHome() {
        val s = makeState()
        s.settlements += settlement(1, at(0, 0))
        s.settlements += settlement(2, at(9, 8))
        assertEquals(Place(Ref.Settlement(2), at(9, 8)), nearestSettlement(s, at(8, 8)))
    }

    private fun settlement(id: Int, home: Int) = Settlement(id, "S$id", home, 0, -1, 0, 0, FloatArray(0), false, 0f, 0f)
}
