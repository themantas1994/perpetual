package game.perpetual.core.behaviour

import game.perpetual.core.world.addBody
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.flow
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.grow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A home is where people can walk to, and worth what they can take there (spec 4.3, 4.4). */
class ReachTest {
    @Test
    fun `a place where all is eaten down to 4 is worth no more than bare ground`() {
        fun worth(biomass: Int): Pair<Float, Float> {
            val s = peopleState()
            val plant = s.addPlant(edible = 8f)
            if (biomass > 0) for (t in 0 until s.world.tiles) s.grow(plant, t, biomass)
            val search = SiteSearch(Walker(FakeOthers()).also { it.beginDay(s) })
            val home = s.tile(16, 16)
            return search.livelihood(s, s.mapContext(), home) to search.edibleNear(s, home)
        }
        assertEquals(worth(0), worth(4))
        assertTrue(worth(5).second > 0f)
    }

    @Test
    fun `places that nobody can walk to do not use up the search`() {
        val s = peopleState(112)
        val one = s.addBody()
        val two = s.addBody()
        // Two rivers with their fords at opposite ends, so that the way round is longer than anyone walks to a new home
        for (y in 41..43) {
            s.flowRow(one, y)
            s.world.water[s.tile(18, y)] = 0
        }
        for (y in 47..49) {
            s.flowRow(two, y)
            s.world.water[s.tile(92, y)] = 0
        }
        for (y in 62..63) for (x in 0 until 112) if (x !in 20..22) s.flow(two, s.tile(x, y))
        val plant = s.addPlant(edible = 8f)
        for (y in 50..80) for (x in 0 until 112) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 80)
        for (y in 30..40) for (x in 64..74) s.grow(plant, s.tile(x, y), 20)
        val search = SiteSearch(Walker(FakeOthers()).also { it.beginDay(s) })
        val found = search.beyond(s, s.mapContext(), s.tile(55, 38))
        assertTrue(found >= 0, "nowhere to go")
        assertTrue(found / 112 <= 40, "${found % 112},${found / 112} is beyond the river")
    }

    @Test
    fun `a band does not settle on the far side of a river from itself`() {
        val s = peopleState(64)
        val river = s.addBody()
        for (y in 32..33) s.flowRow(river, y)
        s.world.water[s.tile(36, 32)] = 0
        s.world.water[s.tile(36, 33)] = 0
        val plant = s.addPlant(edible = 8f)
        for (y in 34..44) for (x in 0 until 64) s.grow(plant, s.tile(x, y), 80)
        for (y in 20..31) for (x in 0 until 64) s.grow(plant, s.tile(x, y), 12)
        repeat(4) { i ->
            s.person(s.tile(20, 31)) {
                sex[it] = (i % 2).toByte()
                age(it, 25f)
            }
        }
        Towns(s).days(1)
        val home = s.settlements.single().home
        assertTrue(home / 64 < 32, "${home % 64},${home / 64}")
    }
}
