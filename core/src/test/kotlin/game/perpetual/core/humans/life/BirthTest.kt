package game.perpetual.core.humans

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.Trait
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BirthTest {
    /** A settled couple per pair on a 64-side world, all of them fed. */
    private class Couples(n: Int, womanAge: Int = 25, manAge: Int = 30, kind: BondKind = BondKind.PARTNER, strength: Float = 60f) {
        val life = Life(calmState(side = 64))
        val s = life.s
        val town = s.addSettlement()
        val women = ArrayList<Int>()
        val men = ArrayList<Int>()

        init {
            repeat(n) {
                women += s.person(Sex.F, womanAge, town.id)
                men += s.person(Sex.M, manAge, town.id)
                s.bond(women[it], men[it], kind, strength)
            }
        }

        fun day() {
            for (i in 0 until s.humans.count) {
                s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                s.humans.health[i] = 100f
            }
            life.day()
        }

        /** How many of the women are pregnant after [days]. */
        fun conceived(days: Int): Int {
            repeat(days) { day() }
            return women.count { s.humans.slotOf(it) >= 0 && s.humans.dueTick[s.slot(it)] >= 0 }
        }
    }

    @Test
    fun `a couple conceives at 0,004 a day at average fertility`() {
        // 0.004 x (2 x 0.5): 100 days give 1 - 0.996^100 = 33 percent
        val couples = Couples(2000)
        val n = couples.conceived(100)
        assertTrue(n in 580..740) { "$n of 2000" }
        assertEquals(couples.s.carried(), couples.s.unborn)
    }

    @Test
    fun `at 9,000 living and unborn a couple conceives half as often`() {
        val couples = Couples(2000)
        couples.s.unborn = 9_000 - couples.s.humans.count
        // 0.002 a day at first and less as places fill: about 300 in 100 days, against 660 without the taper
        val n = couples.conceived(100)
        assertTrue(n in 230..400) { "$n of 2000" }
    }

    @Test
    fun `a pregnancy lasts 270 days, keeps the father's genes and counts at once`() {
        val couples = Couples(1)
        val s = couples.s
        val mother = couples.women[0]
        s.trait(mother, Trait.FERTILITY, 1f)
        s.trait(couples.men[0], Trait.FERTILITY, 1f)
        while (s.unborn == 0) couples.day()
        val slot = s.slot(mother)
        assertEquals(s.tick - 1 + 270, s.humans.dueTick[slot])
        assertEquals(couples.men[0], s.humans.unbornFather[slot])
        assertTrue(s.humans.unbornGenes[slot * 40 + 14] in 108f..132f)
        assertEquals(1, s.humans.did[slot * (11 + s.tree.actions.size) + Instinct.MATE.ordinal].toInt())
        val due = s.humans.dueTick[slot]
        while (couples.life.births().isEmpty()) couples.day()
        assertEquals(due, couples.life.births()[0].tick)
        // A newborn death or the mother's is rare but possible
        assertEquals(0, s.unborn - s.carried())
    }

    @Test
    fun `no child without a partner, at 80 hunger, under 18 or past 45`() {
        fun none(couples: Couples, hunger: Float = 0f) {
            val s = couples.s
            repeat(200) {
                for (i in 0 until s.humans.count) {
                    s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                    s.humans.needs[i * 5 + Need.HUNGER.ordinal] = hunger
                    s.humans.health[i] = 100f
                }
                couples.life.day()
            }
            assertEquals(0, s.unborn)
        }
        none(Couples(200, womanAge = 46))
        none(Couples(200, womanAge = 16))
        none(Couples(200, manAge = 16))
        // Hunger rises by 14 before the lifecycle looks at it
        none(Couples(200), hunger = 66f)
        none(Couples(200, kind = BondKind.FRIEND, strength = 40f))
        none(Couples(200, kind = BondKind.PARENT))
    }

    @Test
    fun `a bonded pair without a partnership can have a child, as can a Perpetual woman past 45`() {
        assertTrue(Couples(500, kind = BondKind.FRIEND, strength = 41f).conceived(100) > 100)

        val old = Couples(500, womanAge = 80)
        for (id in old.women) old.s.humans.soul[old.s.slot(id)] = old.s.nextId++
        assertTrue(old.conceived(100) > 100)
    }

    @Test
    fun `those who are siblings have no child, and no pair lives in two settlements`() {
        val sisters = Couples(200, kind = BondKind.FRIEND)
        for ((w, m) in sisters.women.zip(sisters.men)) {
            sisters.s.humans.mother[sisters.s.slot(w)] = 9999
            sisters.s.humans.mother[sisters.s.slot(m)] = 9999
        }
        assertEquals(0, sisters.conceived(200))

        val apart = Couples(200)
        val other = apart.s.addSettlement(home = 0)
        for (m in apart.men) apart.s.humans.settlement[apart.s.slot(m)] = other.id
        assertEquals(0, apart.conceived(200))
    }

    @Test
    fun `a child under 2 makes another one ten times rarer`() {
        val couples = Couples(2000)
        for (w in couples.women) {
            val baby = couples.s.person(age = 1, settlement = couples.town.id)
            couples.s.humans.mother[couples.s.slot(baby)] = w
        }
        // 0.0004 a day: 100 days give 4 percent
        val n = couples.conceived(100)
        assertTrue(n in 45..115) { "$n of 2000" }
    }

    @Test
    fun `twins come 1,2 times in a hundred and count as two`() {
        val couples = Couples(3000)
        for (id in couples.women + couples.men) couples.s.trait(id, Trait.FERTILITY, 1f)
        couples.conceived(260)
        val s = couples.s
        val pregnant = couples.women.filter { s.humans.slotOf(it) >= 0 }.map { s.humans.unborn[s.slot(it)].toInt() }.filter { it > 0 }
        val twins = pregnant.count { it == 2 }
        assertTrue(pregnant.size > 2000)
        assertTrue(twins in 10..50) { "$twins of ${pregnant.size}" }
        assertEquals(s.carried(), s.unborn)
    }

    @Test
    fun `the child is born into the mother's settlement and seen by those near`() {
        val life = Life()
        val s = life.s
        val town = s.addSettlement()
        val mother = s.person(settlement = town.id, tile = 0)
        val near = s.person(sex = Sex.M, settlement = town.id, tile = 3)
        val far = s.person(sex = Sex.M, settlement = town.id, tile = 4)
        val stranger = s.person(sex = Sex.M, tile = 1)
        s.humans.home[s.slot(mother)] = 2
        s.pregnant(mother, due = 0, father = near)
        life.day()

        val birth = life.births().single()
        val child = birth.actor
        assertEquals(mother, birth.other)
        assertEquals(0, birth.tile)
        assertEquals("Person $mother", birth.otherName)
        assertEquals(false, birth.keep)
        val h = s.humans
        val slot = s.slot(child)
        assertEquals(mother, h.mother[slot])
        assertEquals(near, h.father[slot])
        assertEquals(town.id, h.settlement[slot])
        assertEquals(2, h.home[slot])
        assertEquals(0, h.tile[slot])
        assertEquals(0, h.bornTick[slot])
        assertEquals(100f, h.health[slot])
        assertEquals(-1, h.dueTick[s.slot(mother)])
        assertEquals(0, h.unborn[s.slot(mother)].toInt())
        assertEquals(0, s.unborn)
        assertTrue(0 to Phenomenon.BIRTH_SEEN.ordinal in life.ctx.signs.raised)
        val attended = Counter.BIRTHS_ATTENDED.ordinal
        assertEquals(1, h.experience[s.slot(near) * 10 + attended].toInt())
        for (id in listOf(mother, far, stranger, child)) assertEquals(0, h.experience[s.slot(id) * 10 + attended].toInt())
    }

    @Test
    fun `a child born today has not attended the birth that follows`() {
        val life = Life()
        val s = life.s
        val town = s.addSettlement()
        val mothers = List(20) { s.person(settlement = town.id) }
        for (id in mothers) s.pregnant(id, due = 0, n = 2)
        life.day()
        val attended = Counter.BIRTHS_ATTENDED.ordinal
        val children = life.births().map { it.actor }.filter { s.humans.slotOf(it) >= 0 }
        assertTrue(children.size > 30)
        for (id in children) assertEquals(0, s.humans.experience[s.slot(id) * 10 + attended].toInt())
        // The grown attend each other's: the first mother saw the two children of each of the others
        assertTrue(s.humans.experience[s.slot(mothers[0]) * 10 + attended] > 30)
    }

    @Test
    fun `the soul in the womb passes to the child`() {
        val life = Life()
        val s = life.s
        val mother = s.person()
        s.pregnant(mother, due = 0, souls = intArrayOf(41))
        life.day()
        val child = life.births().single().actor
        assertEquals("inhabit $child 41", life.calls.souls.single())
    }

    @Test
    fun `at conception the soul at the front of the queue takes the pregnancy`() {
        val couples = Couples(1)
        val s = couples.s
        s.soulQueue.addLast(41)
        s.trait(couples.women[0], Trait.FERTILITY, 1f)
        while (s.unborn == 0) couples.day()
        assertEquals(41, s.humans.unbornSouls[s.slot(couples.women[0]) * 2])
        assertEquals(listOf("claim 41"), couples.life.calls.souls)
        assertTrue(s.soulQueue.isEmpty())
    }

    /** Newborn and maternal deaths of [n] births, in that order, where one healer and one midwife have these effects. */
    private fun childbirthDeaths(n: Int, midwife: Float, treat: Float): Pair<Int, Int> {
        val life = Life(calmState(side = 64, tree = treeOf("assistBirth" to Mode.MIDWIFE, "treatHerbs" to Mode.TREAT)))
        val s = life.s
        val town = s.addSettlement()
        val helper = s.person(sex = Sex.M, settlement = town.id)
        val healer = s.person(sex = Sex.M, settlement = town.id)
        s.humans.known[s.slot(helper) * 6] = 1L
        s.humans.known[s.slot(healer) * 6] = 2L
        val calls = object : TestCalls() {
            override fun bestEffect(
                s: game.perpetual.core.contracts.SimState,
                slot: Int,
                mode: Mode,
                ctx: game.perpetual.core.contracts.SimContext,
            ) = if (s.humans.id[slot] == helper && mode == Mode.MIDWIFE) {
                midwife
            } else if (s.humans.id[slot] == healer && mode == Mode.TREAT) {
                treat
            } else {
                0f
            }
        }
        val mothers = List(n) { s.person(settlement = town.id) }
        for (id in mothers) s.pregnant(id, due = 0)
        val system = LifecycleSystem(calls)
        system.update(s, life.ctx)
        val dead = s.events.filter { it.kind == EventKind.DEATH }
        assertTrue(dead.all { it.tag == DeathCause.CHILDBIRTH.name })
        assertEquals(n, s.events.count { it.kind == EventKind.BIRTH })
        assertEquals(0, s.unborn)
        val mothersDead = dead.count { it.actor in mothers }
        return dead.size - mothersDead to mothersDead
    }

    @Test
    fun `childbirth kills 4 percent of newborns and 1,2 of mothers, fewer with a midwife and a healer`() {
        val (babies, mothers) = childbirthDeaths(3000, 0f, 0f)
        assertTrue(babies in 90..150) { "$babies newborns" }
        assertTrue(mothers in 20..55) { "$mothers mothers" }
        // 1/(1 + 4) x 1/(1 + 0.3 x 10) = 1/20
        val (fewBabies, fewMothers) = childbirthDeaths(3000, 4f, 10f)
        assertTrue(fewBabies in 0..16) { "$fewBabies newborns" }
        assertTrue(fewMothers in 0..7) { "$fewMothers mothers" }
    }

    @Test
    fun `a woman who dies on the day she is due dies of her harm, and the child may live`() {
        val life = Life(calmState(side = 64))
        val s = life.s
        val mothers = List(1000) { s.person() }
        for (id in mothers) {
            s.pregnant(id, due = 0)
            s.humans.hurt(s.slot(id), DeathCause.VIOLENCE, 1000f)
        }
        life.day()
        assertTrue(life.deaths().filter { it.actor in mothers }.all { it.tag == DeathCause.VIOLENCE.name })
        assertTrue(life.births().size in 60..150)
        assertEquals(0, s.unborn)
    }
}
