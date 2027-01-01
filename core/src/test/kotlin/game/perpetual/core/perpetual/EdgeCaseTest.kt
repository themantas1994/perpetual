package game.perpetual.core.perpetual

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.Stream
import game.perpetual.core.humans.RealCalls
import game.perpetual.core.humans.addSettlement
import game.perpetual.core.humans.bond
import game.perpetual.core.humans.conceive
import game.perpetual.core.humans.person
import game.perpetual.core.humans.pregnant
import game.perpetual.core.humans.slot
import game.perpetual.core.save.loaded
import game.perpetual.core.save.save
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * T-PER-1: the rows of the table in spec 7.5. Three rows are another assignment's: the node that a later tree drops (A2,
 * `SaveTreeChangeTest`), removing a waiting soul and placing a Perpetual (B13, `GodHandler`).
 */
class EdgeCaseTest {
    @Test
    fun `T-PER-1 a mother who dies with a soul on the way sends it to the front of the queue`() {
        val town = Town()
        val s = town.s
        val carried = town.waitingSoul(s.person())
        val mother = s.person()
        s.pregnant(mother, due = 200)
        s.humans.unbornSouls[s.slot(mother) * 2] = claimSoul(s)
        val waiting = town.waitingSoul(s.person(Sex.M))

        town.die(mother)

        assertEquals(listOf(carried.id, waiting.id), s.soulQueue.toList())
        assertEquals(1, carried.pastLives.size, "an unborn child is no past life")
        assertEquals(0, carried.waitingSince)
    }

    @Test
    fun `T-PER-1 unless the child survives, and then it is reborn`() {
        var survived = 0
        var lost = 0
        for (seed in 1L..80L) {
            val town = Town(seed = seed)
            val s = town.s
            val carried = town.waitingSoul(s.person())
            val mother = s.person()
            s.pregnant(mother, due = 270)
            s.humans.unbornSouls[s.slot(mother) * 2] = claimSoul(s)
            // Day 250 of the pregnancy: the child can live without its mother
            s.tick = 250

            town.die(mother)

            if (s.humans.count == 1) {
                survived++
                assertEquals(carried.id, s.humans.soul[0])
                assertEquals(-1, carried.waitingSince)
            } else {
                lost++
                assertEquals(listOf(carried.id), s.soulQueue.toList())
            }
        }
        assertTrue(survived > 0 && lost > 0) { "$survived lived, $lost did not" }
    }

    @Test
    fun `T-PER-1 when all humans are dead, souls wait, and two fertile adults can end the wait`() {
        val town = Town()
        val s = town.s
        val soul = town.waitingSoul(s.person())

        town.days(3 * 365)
        assertEquals(listOf(soul.id), s.soulQueue.toList())

        val (mother, father) = town.couple()
        town.bear(mother, father)

        assertTrue(s.soulQueue.isEmpty())
        assertEquals(soul.id, s.humans.soul[s.slot(town.reborn())])
    }

    @Test
    fun `T-PER-1 at 10,000 there is no new pregnancy and souls wait until births restart`() {
        val town = Town()
        val s = town.s
        val soul = town.waitingSoul(s.person())
        val (mother, father) = town.couple()
        s.unborn = Limits.MAX_HUMANS - s.humans.count

        conceive(s, s.slot(mother), s.slot(father), town.ctx, RealCalls)

        assertEquals(listOf(soul.id), s.soulQueue.toList())
        s.unborn = 0
        conceive(s, s.slot(mother), s.slot(father), town.ctx, RealCalls)
        assertTrue(s.soulQueue.isEmpty())
    }

    @Test
    fun `T-PER-1 with nobody fertile, souls wait`() {
        val town = Town()
        val s = town.s
        val soul = town.waitingSoul(s.person())
        val settlement = s.addSettlement()
        val woman = s.person(Sex.F, 60, settlement.id)
        val man = s.person(Sex.M, 60, settlement.id)
        // Partners, so that only her age stands between them and a child
        s.bond(woman, man)

        town.days(2 * 365)

        assertEquals(listOf(soul.id), s.soulQueue.toList())
    }

    @Test
    fun `T-PER-1 a pregnant Perpetual who is killed and the soul on the way are handled apart`() {
        val town = Town()
        val s = town.s
        val carried = town.waitingSoul(s.person())
        val mother = s.person()
        val hers = town.perpetual(mother)
        s.pregnant(mother, due = 200)
        s.humans.unbornSouls[s.slot(mother) * 2] = claimSoul(s)

        town.die(mother)

        assertEquals(listOf(carried.id, hers.id), s.soulQueue.toList())
        assertEquals(1, hers.pastLives.size)
        assertEquals(1, carried.pastLives.size)
    }

    @Test
    fun `T-PER-1 dying as an unborn child is no past life, dying as a newborn is one`() {
        val town = Town()
        val s = town.s
        val soul = town.waitingSoul(s.person())
        val (mother, father) = town.couple()
        conceive(s, s.slot(mother), s.slot(father), town.ctx, RealCalls)
        town.die(mother)
        assertEquals(1, soul.pastLives.size)

        val born = s.person(age = 0)
        inhabit(s, born, claimSoul(s))
        town.die(born, DeathCause.CHILDBIRTH)

        assertEquals(2, soul.pastLives.size)
        assertEquals(listOf(soul.id), s.soulQueue.toList())
    }

    @Test
    fun `T-PER-1 a language that nobody speaks any more stays with the soul`() {
        val town = Town()
        val s = town.s
        val old = s.person()
        town.perpetual(old)
        s.minds.getValue(old).languages = intArrayOf(4, 9)
        town.die(old)
        val (mother, father) = town.couple()

        town.bear(mother, father)

        assertArrayEquals(intArrayOf(4, 9), s.minds.getValue(town.reborn()).languages)
    }

    @Test
    fun `T-PER-1 a Perpetual who dies off the world follows the same rules`() {
        val town = Town()
        val s = town.s
        val away = s.person()
        val soul = town.perpetual(away)
        s.humans.awayUntil[s.slot(away)] = s.tick + 1_000

        town.die(away)

        assertEquals(listOf(soul.id), s.soulQueue.toList())
        val (mother, father) = town.couple()
        town.bear(mother, father)
        val child = s.slot(town.reborn())
        assertEquals(soul.id, s.humans.soul[child])
        assertEquals(0, s.humans.awayUntil[child], "reborn on the ground")
    }

    @Test
    fun `T-PER-1 with no oxygen all die and the souls wait`() {
        val town = Town()
        val s = town.s
        val souls = List(2) { town.perpetual(s.person()) }
        s.person()
        s.world.airBase = s.world.airBase.copy(oxygen = 0f)
        s.world.air = s.world.airBase

        town.days(40)

        assertEquals(0, s.humans.count)
        assertEquals(souls.map { it.id }.toSet(), s.soulQueue.toSet())
    }

    @Test
    fun `T-PER-1 a save keeps the queue order and the waiting ticks`() {
        val town = Town()
        val s = town.s
        val first = town.waitingSoul(s.person())
        s.tick = 30
        town.waitingSoul(s.person())
        s.tick = 60
        town.perpetual(s.person())
        releaseSoul(s, claimSoul(s))

        val rng = Stream.entries.associateWith { town.ctx.rng(it).state }
        val back = loaded(save(s, rng), s.tree).state

        assertEquals(s.soulQueue.toList(), back.soulQueue.toList())
        assertEquals(s.souls.map { it.id to it.waitingSince }, back.souls.map { it.id to it.waitingSince })
        assertEquals(first.id, back.soulQueue.first())
    }

    @Test
    fun `T-PER-1 two Perpetuals have an ordinary child unless a soul waits`() {
        val town = Town()
        val s = town.s
        val (mother, father) = town.couple()
        town.perpetual(mother)
        town.perpetual(father)

        val children = town.bear(mother, father)

        assertTrue(children.isNotEmpty())
        for (child in children) assertEquals(-1, s.humans.soul[s.slot(child)])
        assertEquals(2, s.souls.size)
    }
}
