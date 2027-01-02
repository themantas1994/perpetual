package game.perpetual.app.screens.people

import game.perpetual.app.R
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PeopleDataTest {
    /** Ona (101) is a Perpetual who was once Tarek; four souls have no body, two of them in a womb. */
    private fun world(): SimState = makeFullState().apply {
        souls.first { it.id == 401 }.pastLives.apply {
            clear()
            add(PastLife("Tarek", 1, 2, 3, DeathCause.COLD))
        }
    }

    @Test
    fun `every Perpetual is listed, living and not yet born again`() {
        val rows = readPerpetuals(world())
        assertEquals(listOf(401, 402, 405, 404, 403).toSet(), rows.map { it.soul }.toSet())
        assertEquals(5, rows.size)
        val ona = rows.first()
        assertEquals(listOf(101, "Ona"), listOf(ona.human, ona.name))
        assertEquals(Ref.Human(101), ona.ref)
        // The waiting come after the living, the longest wait first, and say whether a child on the way has the soul
        assertEquals(listOf(402, 405, 403, 404), rows.drop(1).map { it.soul })
        assertEquals(listOf(true, true, false, false), rows.drop(1).map { it.onTheWay })
        assertTrue(rows.drop(1).all { !it.living && it.ref == Ref.Soul(it.soul) })
    }

    @Test
    fun `a Perpetual is found by a former name, and followed from the list`() {
        val s = world()
        val found = searchPerpetuals(readPerpetuals(s), " tare ").single()
        assertEquals(listOf("Ona", listOf("Tarek")), listOf(found.name, found.formerNames))
        assertEquals(1, searchPerpetuals(readPerpetuals(s), "ONA").size)
        assertEquals(5, searchPerpetuals(readPerpetuals(s), "").size)
        assertEquals(0, searchPerpetuals(readPerpetuals(s), "zzz").size)

        val session = FakeSession(s)
        val actions = ListActions(CommandSender(session))
        val before = actions.changes
        actions.pin(found.human, true)
        assertEquals(listOf("pin 101 true"), session.calls)
        assertTrue(actions.changes > before)
        s.pins += found.human
        assertTrue(searchPerpetuals(readPerpetuals(s), "tarek").single().pinned)
    }

    @Test
    fun `a soul in a womb is not offered for removal`() {
        val rows = readPerpetuals(world())
        assertEquals(listOf(403, 404), rows.filter { it.removable }.map { it.soul })
    }

    @Test
    fun `the star tells the caller to follow, and to stop, only when the pin is taken`() {
        val session = FakeSession(world())
        val followed = ArrayList<Pair<Int, Boolean>>()
        val actions = ListActions(CommandSender(session)) { human, on -> followed += human to on }
        actions.pin(101, true)
        actions.pin(101, false)
        assertEquals(listOf(101 to true, 101 to false), followed)
        session.canPin = false
        actions.pin(5, true)
        assertEquals(2, followed.size)
    }

    @Test
    fun `a twenty first pin is said to be refused`() {
        val session = FakeSession().apply { canPin = false }
        val sender = CommandSender(session)
        ListActions(sender).pin(5, true)
        assertEquals(R.string.people_pins_full, sender.message)
    }

    @Test
    fun `people are searched, sorted and filtered, and waiting souls are apart`() {
        val s = makeState()
        val bo = s.makeHuman { slot ->
            name[slot] = "Bo"
            bornTick[slot] = -40 * 365
            infection[slot] = 1
        }
        val al = s.makeHuman { slot ->
            name[slot] = "al"
            known[slot * 6] = 0b11
            skill[slot * s.tree.nodes.size] = 60
            skill[slot * s.tree.nodes.size + 1] = 20
        }
        s.pins += al
        val data = readPeople(s)
        fun ids(query: String = "", sort: PeopleSort = PeopleSort.NAME, filter: PeopleFilter = PeopleFilter.ALL) =
            shownPeople(data.people, query, sort, filter).map { it.id }

        assertEquals(listOf(al, bo), ids())
        assertEquals(listOf(bo, al), ids(sort = PeopleSort.AGE))
        assertEquals(listOf(al, bo), ids(sort = PeopleSort.SKILL))
        assertEquals(listOf(al, bo), ids(sort = PeopleSort.NODES))
        assertEquals(listOf(bo), ids(filter = PeopleFilter.SICK))
        assertEquals(listOf(al), ids(filter = PeopleFilter.PINNED))
        assertEquals(emptyList<Int>(), ids(filter = PeopleFilter.PERPETUAL))
        assertEquals(listOf(bo), ids(query = "bo"))
        val row = data.people.first { it.id == al }
        assertEquals(listOf(20, 2, 40), listOf(row.years, row.nodes, row.skill))
        assertFalse(row.sick)
        assertEquals(emptyList<PerpetualRow>(), data.waiting)
    }
}
