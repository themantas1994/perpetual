package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-KNO-1, the instincts: ten of the eleven work for people who know nothing. `mate` is for `LifecycleSystem` (spec 5.4). */
class InstinctTest {
    private fun SimState.did(slot: Int, instinct: Instinct): Int = humans.did(slot, instinct.ordinal)

    private fun assertDoes(instinct: Instinct, s: SimState, slot: Int, days: Int = 1, v: Village = Village(s)) {
        assertTrue(s.humans.known.all { it == 0L }, "somebody knows something")
        v.days(days)
        assertEquals(day(instinct), s.humans.doing[slot].toInt(), "$instinct")
        assertTrue(s.did(slot, instinct) >= 1, "$instinct is counted")
    }

    @Test
    fun `eat`() {
        val s = peopleState()
        s.grow(s.addPlant(edible = 8f), s.tile(17, 16), 80)
        val slot = s.person(s.tile(16, 16)) { need(it, Need.HUNGER, 80f) }
        assertDoes(Instinct.EAT, s, slot)
        assertTrue(s.humans.need(slot, Need.HUNGER) < 80f)
    }

    @Test
    fun `drink`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 6))
        val slot = s.person(s.tile(16, 16)) { need(it, Need.THIRST, 95f) }
        assertDoes(Instinct.MOVE, s, slot)
        s.humans.need(slot, Need.THIRST, 95f)
        Village(s).days(2)
        assertEquals(0f, s.humans.need(slot, Need.THIRST))
        assertTrue(s.did(slot, Instinct.DRINK) >= 1)
    }

    @Test
    fun `sleep and rest`() {
        val s = peopleState()
        val town = s.contentTown(s.tile(16, 16))
        s.flow(s.addBody(), s.tile(16, 17))
        val slot = s.person(s.tile(16, 16), town) {
            health[it] = 30f
            home[it] = town.home
        }
        assertDoes(Instinct.SLEEP, s, slot)
    }

    @Test
    fun `move`() {
        val s = peopleState(64)
        val town = s.contentTown(s.tile(30, 30))
        s.flow(s.addBody(), s.tile(30, 31))
        val slot = s.person(s.tile(30, 30), town) {
            home[it] = town.home
            trait(it, Trait.CURIOSITY, 1f)
        }
        val v = Village(s)
        v.days(3)
        assertDoes(Instinct.MOVE, s, slot, v = v)
    }

    @Test
    fun `shelterNatural`() {
        val s = peopleState()
        val town = s.town(s.tile(16, 16), food = 10_000f)
        s.flow(s.addBody(), s.tile(16, 17))
        assertDoes(Instinct.SHELTER_NATURAL, s, s.person(s.tile(16, 16), town))
    }

    private fun wolf(s: SimState, x: Int, y: Int) {
        val wolf = s.addAnimalSpecies(size = 4f)
        s.animalSpecies[wolf].eatsAnimals = intArrayOf(0)
        s.animals.energy[s.addAnimal(wolf, s.tile(x, y))] = 10f
    }

    @Test
    fun `flee`() {
        val s = peopleState()
        wolf(s, 18, 16)
        val slot = s.person(s.tile(16, 16))
        assertDoes(Instinct.FLEE, s, slot)
        assertEquals(6, apart(s, s.humans.tile[slot], s.tile(18, 16)))
    }

    @Test
    fun `fightBody, when there is no way out`() {
        val s = peopleState()
        val lake = s.addBody()
        s.flow(lake, s.tile(1, 0), s.tile(1, 1), s.tile(0, 1))
        wolf(s, 2, 2)
        assertDoes(Instinct.FIGHT_BODY, s, s.person(s.tile(0, 0)))
    }

    @Test
    fun `careForYoung`() {
        val s = peopleState()
        val town = s.contentTown(s.tile(16, 16))
        s.flow(s.addBody(), s.tile(16, 17))
        val mother = s.person(town.home, town)
        val child = s.person(town.home, town) {
            age(it, 1f)
            this.mother[it] = id[mother]
            need(it, Need.HUNGER, 28f)
            need(it, Need.THIRST, 34f)
        }
        Village(s).days(1)
        assertEquals(1, s.did(mother, Instinct.CARE_FOR_YOUNG))
        assertEquals(0f, s.humans.need(child, Need.HUNGER))
        assertEquals(0f, s.humans.need(child, Need.THIRST))
    }

    @Test
    fun `callOut, for company that is not there`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(16, 17))
        s.build(SiteType.HUT, s.tile(16, 16))
        val slot = s.person(s.tile(16, 16)) {
            home[it] = s.tile(16, 16)
            trait(it, Trait.CURIOSITY, 0f)
            need(it, Need.SOCIAL, 80f)
        }
        s.setAir { copy(warmth = 9f) }
        assertDoes(Instinct.CALL_OUT, s, slot)
    }

    @Test
    fun `imitate`() {
        val s = peopleState()
        val town = s.contentTown(s.tile(16, 16))
        town.stock[Good.TOOLS.ordinal] = 0f
        s.flow(s.addBody(), s.tile(16, 17))
        s.setAir { copy(warmth = 9f) }
        val slots = List(2) {
            s.person(town.home, town) { slot ->
                home[slot] = town.home
                trait(slot, Trait.CURIOSITY, 0f)
            }
        }
        assertDoes(Instinct.IMITATE, s, slots[0])
        assertEquals(Purpose.MAKE.ordinal, s.humans.purpose[slots[0]].toInt())
    }

    @Test
    fun `there are eleven, and the one left out is mate`() {
        val here = setOf(
            Instinct.EAT, Instinct.DRINK, Instinct.SLEEP, Instinct.MOVE, Instinct.SHELTER_NATURAL, Instinct.FLEE,
            Instinct.FIGHT_BODY, Instinct.CARE_FOR_YOUNG, Instinct.CALL_OUT, Instinct.IMITATE,
        )
        assertEquals(listOf(Instinct.MATE), Instinct.entries - here)
        assertEquals(Sex.F.ordinal, 0)
    }
}
