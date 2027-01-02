package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Safety and `flee` (spec 4.5). */
class SafetyTest {
    private fun SimState.wolf(x: Int, y: Int) {
        val wolf = addAnimalSpecies(size = 4f)
        animalSpecies[wolf].eatsAnimals = intArrayOf(0)
        animals.energy[addAnimal(wolf, tile(x, y))] = 10f
    }

    private fun SimState.home(slot: Int, tile: TileIndex) {
        build(SiteType.HUT, tile)
        humans.home[slot] = tile
    }

    /** Where someone at 16, 16 with a home at [home] is after a day beside a wolf at 18, 16. */
    private fun fled(home: Pair<Int, Int>?, patch: SimState.() -> Unit = {}): Pair<Int, Int> {
        val s = peopleState()
        s.wolf(18, 16)
        val slot = s.person(s.tile(16, 16))
        if (home != null) s.home(slot, s.tile(home.first, home.second))
        s.patch()
        Village(s).days(1)
        assertEquals(day(Instinct.FLEE), s.humans.doing[slot].toInt())
        return s.humans.tile[slot].let { it % 32 to it / 32 }
    }

    @Test
    fun `marks of dangers fit a larger map that has as many blocks`() {
        val dangers = Dangers()
        dangers.read(peopleState(60), Blocks(60))
        val s = peopleState(64)
        s.wolf(63, 63)
        val slot = s.person(s.tile(62, 63))
        dangers.read(s, Blocks(64))
        assertEquals(s.tile(63, 63), dangers.nearestTo(s, slot))
    }

    @Test
    fun `they flee home if they can reach it that day, even past the danger`() {
        assertEquals(16 to 20, fled(16 to 20))
        assertEquals(20 to 16, fled(20 to 16))
        assertEquals(12, fled(16 to 21).first, "a day does not reach that far, so straight away")
        assertEquals(12, fled(null).first)
    }

    @Test
    fun `a home behind water is not within a day`() {
        val lake = fled(16 to 19) { flow(addBody(), *IntArray(32) { tile(it, 18) }) }
        assertEquals(12, lake.first)
    }

    @Test
    fun `a home over hard ground may be too far`() {
        val s = fled(16 to 19) { paint(addMaterial(hardness = 8f), *IntArray(32 * 2) { tile(it % 32, 17 + it / 32) }) }
        assertEquals(12, s.first, "2 + 2 + 1 is more than 4")
    }

    @Test
    fun `they plan at once when danger comes, and again when it has gone`() {
        val s = peopleState()
        s.tick = 1
        val slot = s.person(s.tile(16, 16))
        val town = s.contentTown(s.tile(16, 16))
        s.humans.settlement[slot] = town.id
        s.humans.busy(slot, Purpose.HEALTH, target = town.home)
        s.wolf(18, 16)
        val v = Village(s)
        v.days(1)
        assertEquals(day(Instinct.FLEE), s.humans.doing[slot].toInt())
        s.animals.energy[0] = 90f
        v.days(1)
        assertTrue(s.humans.doing[slot].toInt() != day(Instinct.FLEE))
    }

    @Test
    fun `the armed stand and use their arms, others do not turn to law or forecasts`() {
        fun doing(vararg given: String): Int {
            val s = peopleState { world.materials[0].hardness = 5f }
            s.wolf(18, 16)
            val slot = s.person(s.tile(16, 16)) { learnTo(it, *given) }
            Village(s, Mode.ARM to FakeRule(), Mode.ORDER to FakeRule()).days(1)
            return s.humans.doing[slot].toInt()
        }
        assertEquals(day("throw"), doing("throw", "keepLaw"))
        assertEquals(day(Instinct.FLEE), doing("keepLaw"))
    }

    @Test
    fun `at home they stay`() {
        val s = peopleState()
        s.wolf(18, 16)
        val slot = s.person(s.tile(16, 16))
        s.home(slot, s.tile(16, 16))
        Village(s).days(1)
        assertTrue(s.humans.doing[slot].toInt() != day(Instinct.FLEE))
    }

    @Test
    fun `violence at home calls for law, not for flight`() {
        val s = peopleState()
        val town = s.contentTown(s.tile(16, 16)).also { it.violenceRate = 1f }
        s.flow(s.addBody(), s.tile(16, 17))
        val slot = s.person(town.home, town) { learnTo(it, "keepLaw") }
        s.humans.home[slot] = town.home
        val rule = FakeRule()
        Village(s, Mode.ORDER to rule).days(1)
        assertEquals(listOf("keepLaw"), rule.worked.map { it.action })
    }

    @Test
    fun `people flee from raiders as they do from animals`() {
        val s = peopleState()
        val town = s.town(s.tile(16, 16))
        val slot = s.person(town.home, town)
        s.person(s.tile(18, 16)) { doing[it] = Instinct.FIGHT_BODY.ordinal.toShort() }
        Village(s).days(1)
        assertEquals(12, s.humans.tile[slot] % 32)
    }
}
