package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The searches for animals against a plain look at every animal, also while they are caught and tamed during the day. */
class AnimalMapTest {
    private val side = 32

    private class Found(val kit: Kit, val tally: Tally) {
        val s = kit.s
        val map = tally.animals

        /** The id of the nearest wild animal that [fits], of equals the lowest, -1 for none. */
        fun nearest(from: TileIndex, range: Int, fits: (Int) -> Boolean): Int {
            val animals = s.animals
            var best = -1
            var away = range + 1
            for (slot in 0 until animals.count) {
                if (animals.owner[slot] >= 0 || !fits(slot)) continue
                val far = tilesBetween(s.world.side, from, animals.tile[slot])
                if (far < away || (far == away && best >= 0 && animals.id[slot] < best)) {
                    best = animals.id[slot]
                    away = far
                }
            }
            return best
        }

        fun isWater(slot: Int): Boolean = s.animalSpecies[s.animals.species[slot].toInt()].habitat == Habitat.WATER

        fun idOf(slot: Int): Int = if (slot < 0) -1 else s.animals.id[slot]
    }

    @Test
    fun `each search finds what a look at every animal finds`() {
        val rng = createRng(5, Stream.WORLD_GEN)
        repeat(20) { round ->
            val kit = Kit(side = side)
            val mild = kit.animalSpecies(temper = 2f)
            val fierce = kit.animalSpecies(temper = 8f)
            val fish = kit.animalSpecies(temper = 1f, habitat = Habitat.WATER)
            repeat(10 + round * 15) {
                val species = intArrayOf(mild, fierce, fish)[rng.int(3)]
                kit.animal(species, rng.int(side * side), owner = if (rng.int(8) == 0) kit.town.id else -1)
            }
            val tally = Tally()
            val found = Found(kit, tally)
            val game = IntArray(8)
            repeat(200) {
                tally.begin(kit.s)
                val from = rng.int(side * side)
                val map = found.map
                val s = found.s
                val about = "round $round, from $from"
                assertEquals(found.nearest(from, 4) { !found.isWater(it) }, found.idOf(map.landPrey(s, from)), "land, $about")
                assertEquals(found.nearest(from, 3) { found.isWater(it) }, found.idOf(map.fish(s, from, far = false)), "fish, $about")
                assertEquals(found.nearest(from, 7) { found.isWater(it) }, found.idOf(map.fish(s, from, far = true)), "far, $about")
                assertEquals(
                    found.nearest(from, 4) { !found.isWater(it) && s.animals.temper[it] <= 3f },
                    found.idOf(map.tamable(s, from)),
                    "tamable, $about",
                )
                map.lowestLand(s, from, 10, game)
                val land = (0 until s.animals.count)
                    .filter { s.animals.owner[it] < 0 && !found.isWater(it) && tilesBetween(side, from, s.animals.tile[it]) <= 10 }
                    .map { s.animals.id[it] }
                    .sorted()
                assertEquals((land + List(game.size) { -1 }).take(game.size), game.toList(), "lowest, $about")
                // Somebody catches one, and somebody tames one
                if (s.animals.count > 0 && rng.int(4) == 0) s.animals.remove(rng.int(s.animals.count))
                if (s.animals.count > 0 && rng.int(4) == 0) s.animals.owner[rng.int(s.animals.count)] = kit.town.id
            }
        }
    }
}
