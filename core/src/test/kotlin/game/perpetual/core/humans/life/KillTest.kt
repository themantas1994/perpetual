package game.perpetual.core.humans

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Sex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KillTest {
    private val life = Life()
    private val s = life.s
    private val calls = life.calls
    private fun kill(id: Int, cause: DeathCause = DeathCause.GOD) = kill(s, id, cause, life.ctx, calls)

    @Test
    fun `a death is told and the body removed, and the mind stays for the memory system`() {
        val id = s.person()
        val other = s.person()
        kill(id, DeathCause.ACCIDENT)
        val e = s.events.single()
        assertEquals(EventKind.DEATH, e.kind)
        assertEquals(id, e.actor)
        assertEquals(-1, e.other)
        assertEquals("ACCIDENT", e.tag)
        assertEquals("Person $id", e.actorName)
        assertEquals(false, e.keep)
        assertEquals(-1, s.humans.slotOf(id))
        // `MemorySystem` still needs the bonds of the dead, and removes the mind after it has read them
        assertTrue(id in s.minds && other in s.minds)
        assertEquals(1, s.humans.count)
    }

    @Test
    fun `the deaths of pinned people and Perpetuals go to the chronicle`() {
        val pinned = s.person()
        val perpetual = s.person()
        s.person()
        s.pins += pinned
        s.humans.soul[s.slot(perpetual)] = 77
        kill(pinned)
        kill(perpetual)
        assertTrue(s.events.all { it.keep })
        assertEquals(77, s.events[1].other)
        assertEquals(listOf("death $perpetual GOD"), calls.souls)
    }

    @Test
    fun `those in the same block have seen a death`() {
        val near = s.person(tile = 1)
        val far = s.person(tile = 15)
        val dying = s.person(tile = 0)
        kill(dying)
        val at = Counter.DEATHS_SEEN.ordinal
        assertEquals(1, s.humans.experience[s.slot(near) * 10 + at].toInt())
        assertEquals(0, s.humans.experience[s.slot(far) * 10 + at].toInt())
    }

    @Test
    fun `the death of the last person empties the world`() {
        val id = s.person()
        kill(id)
        val e = s.events.last()
        assertEquals(EventKind.WORLD_EMPTY, e.kind)
        assertTrue(e.keep)
    }

    @Test
    fun `killing someone who is not alive changes nothing`() {
        kill(12345)
        assertTrue(s.events.isEmpty())
    }

    @Test
    fun `before 240 days the unborn die with their mother, and their souls go back`() {
        val mother = s.person()
        s.pregnant(mother, due = 100, n = 2, souls = intArrayOf(41, 42))
        // 270 - 100 = 170 days along
        kill(mother)
        assertEquals(0, s.unborn)
        assertEquals(1, s.events.count { it.kind == EventKind.DEATH })
        assertEquals(0, s.events.count { it.kind == EventKind.BIRTH })
        assertEquals(listOf("release 42", "release 41"), calls.souls)
        assertEquals(listOf(41, 42), s.soulQueue.toList())
    }

    @Test
    fun `her own soul and the child's are handled apart`() {
        val mother = s.person()
        s.humans.soul[s.slot(mother)] = 7
        s.pregnant(mother, due = 200, souls = intArrayOf(41))
        kill(mother, DeathCause.VIOLENCE)
        // The child's soul first, so her own soul cannot enter the womb that ended
        assertEquals(listOf("release 41", "death $mother VIOLENCE"), calls.souls)
    }

    @Test
    fun `on day 239 no child lives, even where operate is known`() {
        assertEquals(0, survivors(2000, known = true, days = 239))
    }

    /** How many of [n] unborn, [days] along, live through their mother's death. */
    private fun survivors(n: Int, known: Boolean, days: Int = 240): Int {
        val life = Life(calmState(side = 64, tree = workTree()))
        val s = life.s
        val town = s.addSettlement()
        if (known) {
            val surgeon = s.person(sex = Sex.M, settlement = town.id)
            // operate is action 4 of the work tree
            s.humans.known[s.slot(surgeon) * 6] = 1L shl 4
        }
        val mothers = List(n) { s.person(settlement = town.id) }
        for (id in mothers) s.pregnant(id, due = s.tick + 270 - days)
        for (id in mothers) kill(s, id, DeathCause.ACCIDENT, life.ctx, life.calls)
        assertEquals(0, s.unborn)
        val born = s.events.count { it.kind == EventKind.BIRTH }
        assertEquals(born, s.humans.count - if (known) 1 else 0)
        return born
    }

    @Test
    fun `from 240 days the child lives one time in ten, or one in two where operate is known`() {
        val plain = survivors(2000, known = false)
        val operated = survivors(2000, known = true)
        assertTrue(plain in 150..250) { "$plain" }
        assertTrue(operated in 900..1100) { "$operated" }
    }
}
