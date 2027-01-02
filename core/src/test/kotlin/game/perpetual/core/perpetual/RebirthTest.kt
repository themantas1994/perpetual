package game.perpetual.core.perpetual

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.humans.RealCalls
import game.perpetual.core.humans.addSettlement
import game.perpetual.core.humans.bond
import game.perpetual.core.humans.bondBetween
import game.perpetual.core.humans.conceive
import game.perpetual.core.humans.person
import game.perpetual.core.humans.slot
import game.perpetual.core.knowledge.TreeLoader
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A woman and a man of one settlement. */
internal fun Town.couple(): Pair<Int, Int> {
    val town = s.addSettlement()
    val mother = s.person(Sex.F, 25, town.id)
    val father = s.person(Sex.M, 25, town.id)
    s.bond(mother, father)
    return mother to father
}

/** Conceives now and lives to the birth. Returns the ids of the children. */
internal fun Town.bear(mother: Int, father: Int): List<Int> {
    conceive(s, s.slot(mother), s.slot(father), ctx, RealCalls)
    days(271)
    val h = s.humans
    return (0 until h.count).filter { h.mother[it] == mother }.map { h.id[it] }
}

/** The one child born with a soul. */
internal fun Town.reborn(): Int = rebirths().single().actor

/** T-PER-2 and the rules of 7.1, 7.3 and 7.4 that act at birth. */
class RebirthTest {
    private val shipped: TechTree = TreeLoader.load(javaClass.getResource("/tech-tree.json")!!.readText())

    @Test
    fun `T-PER-2 reborn with new genes, the same memories and skills, and grows into them`() {
        val town = Town(shipped)
        val s = town.s
        val h = s.humans
        val speech = shipped.node("speech")
        val spear = shipped.node("spear")
        val old = s.person(Sex.M, 60)
        val soul = town.perpetual(old)
        val before = s.slot(old)
        for (node in listOf(shipped.node("gestures"), speech, shipped.node("sharp-stone"), spear)) {
            h.known[before * 6 + node.index / 64] = h.known[before * 6 + node.index / 64] or (1L shl (node.index % 64))
            h.skill[before * shipped.nodes.size + node.index] = 80
        }
        h.phenomena[before] = 77L
        h.experience[before * 10] = 900
        h.bestSeen[before * 18 + 2] = 3
        h.bestHandled[before * 18 + 17] = 4
        val deeds = Instinct.entries.size + shipped.actions.size
        h.did[before * deeds + deeds - 1] = 5
        val known = h.known.copyOfRange(before * 6, before * 6 + 6)
        val traits = h.traits.copyOfRange(before * 8, before * 8 + 8)
        val oldName = h.name[before]
        val remembered = memory(3, 40, 30, weight = 12f)
        s.minds.getValue(old).memories += remembered
        town.die(old)

        val (mother, father) = town.couple()
        town.bear(mother, father)
        val child = town.reborn()
        val slot = s.slot(child)

        assertNotEquals(old, child)
        assertNotEquals(oldName, h.name[slot])
        assertFalse(traits.contentEquals(h.traits.copyOfRange(slot * 8, slot * 8 + 8)), "new genes")
        assertArrayEquals(known, h.known.copyOfRange(slot * 6, slot * 6 + 6))
        assertEquals(80, h.skill[slot * shipped.nodes.size + spear.index].toInt())
        assertEquals(77L, h.phenomena[slot])
        assertEquals(900, h.experience[slot * 10].toInt())
        assertEquals(3, h.bestSeen[slot * 18 + 2].toInt())
        assertEquals(4, h.bestHandled[slot * 18 + 17].toInt())
        assertEquals(5, h.did[slot * deeds + deeds - 1].toInt())
        // The skills count as used on the day of birth, in units of 30 days
        assertEquals(h.bornTick[slot] / 30, h.lastUsed[slot * shipped.nodes.size + spear.index].toInt())
        val memories = s.minds.getValue(child).memories
        assertTrue(memories.any { it === remembered || (it.tick == 3 && it.tile == 40 && it.weight == 12f) })
        assertEquals(soul.id, h.soul[slot])

        fun atAge(years: Int) {
            s.tick = h.bornTick[s.slot(child)] + years * 365
        }
        atAge(1)
        assertFalse(bodyCan(s, s.slot(child), speech))
        atAge(2)
        assertTrue(bodyCan(s, s.slot(child), speech))
        assertFalse(bodyCan(s, s.slot(child), spear))
        atAge(12)
        assertTrue(bodyCan(s, s.slot(child), spear))
        s.tick--
        assertFalse(bodyCan(s, s.slot(child), spear))
    }

    @Test
    fun `rebirth raises one kept event with the soul and its first name, and the child remembers it`() {
        val town = Town()
        val s = town.s
        val old = s.person(Sex.M)
        val firstName = s.humans.name[s.slot(old)]
        val soul = town.waitingSoul(old)
        val (mother, father) = town.couple()

        town.bear(mother, father)

        val event = town.rebirths().single()
        assertEquals(soul.id, event.other)
        assertEquals(firstName, event.otherName)
        assertEquals(s.humans.name[s.slot(event.actor)], event.actorName)
        assertEquals(s.humans.tile[s.slot(event.actor)], event.tile)
        assertTrue(event.keep)
        assertTrue(s.minds.getValue(event.actor).memories.any { it.kind == EventKind.REBIRTH })
        assertEquals(-1, soul.waitingSince)
        assertTrue(s.soulQueue.isEmpty())
    }

    @Test
    fun `the soul of a living body holds nothing but its past`() {
        val town = Town()
        val s = town.s
        val old = s.person()
        val soul = town.perpetual(old)
        s.minds.getValue(old).memories += memory(0, 1, 1)
        s.humans.known[s.slot(old) * 6] = 3L
        town.die(old)
        val (mother, father) = town.couple()

        town.bear(mother, father)

        assertTrue(soul.memories.isEmpty())
        assertTrue(soul.bonds.isEmpty())
        assertEquals(0L, soul.known[0])
        assertEquals(1, soul.pastLives.size)
    }

    @Test
    fun `bonds to the living come back at half strength as friends on both sides, and the dead are dropped`() {
        val town = Town()
        val s = town.s
        val friend = s.person()
        val rival = s.person()
        val gone = s.person()
        val old = s.person(Sex.M)
        town.perpetual(old)
        s.bond(old, friend, BondKind.PARTNER, 80f)
        s.bond(old, rival, BondKind.RIVAL, -40f)
        s.bond(old, gone, BondKind.FRIEND, 50f)
        town.die(old)
        town.die(gone)
        val (mother, father) = town.couple()

        conceive(s, s.slot(mother), s.slot(father), town.ctx, RealCalls)
        town.days(270)
        // The day of birth, before anyone drifts further apart or together
        town.days(1)
        val child = town.reborn()

        val bonds = s.minds.getValue(child).bonds
        assertTrue(bonds.none { it.other == gone || it.other == old })
        assertEquals(BondKind.FRIEND, bonds.single { it.other == friend }.kind)
        assertEquals(BondKind.FRIEND, bonds.single { it.other == rival }.kind)
        assertEquals(40f, bondBetween(s, child, friend), 0.001f)
        assertEquals(40f, bondBetween(s, friend, child), 0.001f)
        assertEquals(-20f, bondBetween(s, child, rival), 0.001f)
        assertEquals(-20f, bondBetween(s, rival, child), 0.001f)
    }

    @Test
    fun `a former partner who is now the mother is family`() {
        val town = Town()
        val s = town.s
        val settlement = s.addSettlement()
        val mother = s.person(Sex.F, 25, settlement.id)
        val father = s.person(Sex.M, 25, settlement.id)
        val old = s.person(Sex.M, 30, settlement.id)
        town.perpetual(old)
        s.bond(old, mother, BondKind.PARTNER, 90f)
        town.die(old)

        town.bear(mother, father)
        val child = town.reborn()

        assertEquals(BondKind.PARENT, s.minds.getValue(child).bonds.single { it.other == mother }.kind)
    }

    @Test
    fun `a newborn that dies on the day of birth is one more past life and the soul is claimed again`() {
        val town = Town()
        val s = town.s
        val soul = town.waitingSoul(s.person())
        val (mother, father) = town.couple()
        conceive(s, s.slot(mother), s.slot(father), town.ctx, RealCalls)
        town.days(270)
        val h = s.humans
        // The birth itself, with the child dying before the day is out
        val child = s.nextId
        val lifecycle = game.perpetual.core.humans.LifecycleSystem()
        lifecycle.update(s, town.ctx)
        if (h.slotOf(child) >= 0) town.die(child, DeathCause.CHILDBIRTH)
        game.perpetual.core.humans.MemorySystem().update(s, town.ctx)

        assertEquals(2, soul.pastLives.size)
        assertEquals(listOf(soul.id), s.soulQueue.toList())
        assertEquals(s.tick, soul.waitingSince)
        assertTrue(soul.memories.any { it.kind == EventKind.REBIRTH }, "the memory of a life that was over at once")
    }
}
