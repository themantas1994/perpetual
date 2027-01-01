package game.perpetual.core.perpetual

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Sex
import game.perpetual.core.humans.person
import game.perpetual.core.humans.pregnant
import game.perpetual.core.humans.slot
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 7.2: how a soul waits, and how it finds a womb. */
class SoulQueueTest {
    @Test
    fun `death with no pregnancy puts the soul at the back of the queue with the tick of the death`() {
        val town = Town()
        val s = town.s
        val first = town.waitingSoul(s.person())
        s.tick = 40
        val second = town.waitingSoul(s.person())

        assertEquals(listOf(first.id, second.id), s.soulQueue.toList())
        assertEquals(0, first.waitingSince)
        assertEquals(40, second.waitingSince)
    }

    @Test
    fun `claiming takes the front soul, and releasing puts it back in front with its tick`() {
        val town = Town()
        val s = town.s
        val first = town.waitingSoul(s.person())
        s.tick = 10
        val second = town.waitingSoul(s.person())
        s.tick = 20

        assertEquals(first.id, claimSoul(s))
        assertEquals(listOf(second.id), s.soulQueue.toList())
        releaseSoul(s, first.id)

        assertEquals(listOf(first.id, second.id), s.soulQueue.toList())
        assertEquals(0, first.waitingSince)
    }

    @Test
    fun `claiming from an empty queue gives no soul`() {
        assertEquals(-1, claimSoul(Town().s))
    }

    @Test
    fun `a soul that is released twice, or is gone, does not stand in the queue twice`() {
        val town = Town()
        val soul = town.waitingSoul(town.s.person())

        releaseSoul(town.s, soul.id)
        releaseSoul(town.s, 9_999)

        assertEquals(listOf(soul.id), town.s.soulQueue.toList())
    }

    @Test
    fun `a death enters a pregnancy with more than 30 days left and takes the tick of the death`() {
        val town = Town()
        val s = town.s
        s.tick = 100
        val mother = s.person()
        s.pregnant(mother, due = 131)

        val soul = town.waitingSoul(s.person(Sex.M))

        assertEquals(soul.id, s.humans.unbornSouls[s.slot(mother) * 2])
        assertTrue(s.soulQueue.isEmpty())
        assertEquals(100, soul.waitingSince)
    }

    @Test
    fun `a pregnancy with 30 days or fewer left takes no soul from a death`() {
        val town = Town()
        val s = town.s
        s.tick = 100
        val mother = s.person()
        s.pregnant(mother, due = 130)

        val soul = town.waitingSoul(s.person(Sex.M))

        assertEquals(-1, s.humans.unbornSouls[s.slot(mother) * 2])
        assertEquals(listOf(soul.id), s.soulQueue.toList())
    }

    @Test
    fun `each of twins carries one soul, and a third waits`() {
        val town = Town()
        val s = town.s
        val mother = s.person()
        s.pregnant(mother, due = 200, n = 2)

        val souls = List(3) { town.waitingSoul(s.person(Sex.M)) }

        val slot = s.slot(mother)
        assertArrayEquals(intArrayOf(souls[0].id, souls[1].id), s.humans.unbornSouls.copyOfRange(slot * 2, slot * 2 + 2))
        assertEquals(listOf(souls[2].id), s.soulQueue.toList())
    }

    @Test
    fun `the pregnancy is chosen at random`() {
        val chosen = HashSet<Int>()
        for (seed in 1L..40L) {
            val town = Town(seed = seed)
            val s = town.s
            val mothers = List(3) { s.person() }
            for (mother in mothers) s.pregnant(mother, due = 200)

            val soul = town.waitingSoul(s.person(Sex.M))

            val with = mothers.filter { s.humans.unbornSouls[s.slot(it) * 2] == soul.id }
            assertEquals(1, with.size)
            chosen += with.single()
        }
        assertEquals(3, chosen.size)
    }

    @Test
    fun `death copies the body into the soul and adds a past life`() {
        val town = Town()
        val s = town.s
        val friend = s.person()
        val id = s.person(age = 50)
        val soul = town.perpetual(id)
        val born = s.humans.bornTick[s.slot(id)]
        val name = s.humans.name[s.slot(id)]
        val slot = s.slot(id)
        val h = s.humans
        h.tile[slot] = 7
        h.known[slot * 6] = 0b101
        h.skill[slot * 6 + 2] = 70
        h.phenomena[slot] = 9L
        h.bestSeen[slot * 18 + 1] = 4
        h.bestHandled[slot * 18 + 2] = 5
        h.experience[slot * 10 + 3] = 6
        h.did[slot * 17 + 4] = 8
        val mind = s.minds.getValue(id)
        mind.memories += memory(0, 3, 20)
        mind.bonds += Bond(friend, BondKind.FRIEND, 60f)
        mind.languages = intArrayOf(12)
        s.tick = 500

        town.die(id, DeathCause.COLD)

        assertArrayEquals(longArrayOf(0b101, 0, 0, 0, 0, 0), soul.known)
        assertEquals(70, soul.skill[2].toInt())
        assertEquals(9L, soul.phenomena)
        assertEquals(4, soul.bestSeen[1].toInt())
        assertEquals(5, soul.bestHandled[2].toInt())
        assertEquals(6, soul.experience[3].toInt())
        assertEquals(8, soul.did[4].toInt())
        assertEquals(1, soul.memories.size)
        assertEquals(listOf(friend), soul.bonds.map { it.other })
        assertArrayEquals(intArrayOf(12), soul.languages)
        assertNotSame(mind.memories, soul.memories)
        assertNotSame(mind.bonds, soul.bonds)
        assertNotSame(mind.bonds.single(), soul.bonds.single())
        assertNotSame(mind.languages, soul.languages)
        val life = soul.pastLives.single()
        assertEquals(name, life.name)
        assertEquals(born, life.bornTick)
        assertEquals(500, life.diedTick)
        assertEquals(7, life.tile)
        assertEquals(DeathCause.COLD, life.cause)
    }

    @Test
    fun `the death of an ordinary person leaves no soul`() {
        val town = Town()
        val id = town.s.person()

        onDeath(town.s, id, DeathCause.GOD, town.ctx)
        town.die(id)

        assertTrue(town.s.souls.isEmpty())
        assertTrue(town.s.soulQueue.isEmpty())
    }
}
