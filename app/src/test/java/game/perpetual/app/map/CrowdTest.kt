package game.perpetual.app.map

import game.perpetual.app.session.Speed
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Snapshot
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CrowdTest {
    private val crowd = Crowd()
    private val second = 1_000_000_000L

    /** All of a map of 100 tiles at 10 pixels a tile. */
    private val all = CameraView(50f, 50f, 10f, 1000, 1000, 100)

    private fun tile(x: Int, y: Int) = y * 100 + x

    private fun snapshot(tick: Int, people: List<Pair<Int, Int>> = emptyList(), animals: List<Pair<Int, Int>> = emptyList()) =
        Snapshot(100).also { s ->
            s.tick = tick
            people.forEachIndexed { i, (id, tile) ->
                s.humanId[i] = id
                s.humanTile[i] = tile
            }
            animals.forEachIndexed { i, (id, tile) ->
                s.animalId[i] = id
                s.animalTile[i] = tile
            }
            s.humanCount = people.size
            s.animalCount = animals.size
        }

    private class Sprite(val from: Pair<Int, Int>, val to: Pair<Int, Int>, val cell: Int)

    private fun pick(view: CameraView = all, dots: Boolean = false): List<Sprite> {
        val out = ByteArray(Crowd.MOST * Crowd.BYTES)
        val b = { i: Int -> out[i].toInt() and 0xFF }
        return List(crowd.pick(view, dots, out)) {
            val i = it * Crowd.BYTES
            Sprite(b(i) to b(i + 1), b(i + 2) to b(i + 3), b(i + 5) * AtlasLayout.COLUMNS + b(i + 4))
        }
    }

    @Test
    fun `people stand on top of animals and followed people on top of all`() {
        val s = snapshot(1, people = listOf(1 to tile(5, 5), 2 to tile(6, 5)), animals = listOf(3 to tile(5, 5)))
        s.humanFlags[0] = 8
        s.humanFlags[1] = 3
        s.animalSpecies[0] = 11
        crowd.take(s, 0, Speed.PAUSED)
        assertEquals(listOf(AtlasLayout.animal(11), AtlasLayout.person(3), AtlasLayout.person(8)), pick().map { it.cell })
        assertEquals(
            listOf(AtlasLayout.animalDot(11), AtlasLayout.personDot(3), AtlasLayout.personDot(8)),
            pick(dots = true).map {
                it.cell
            },
        )
    }

    @Test
    fun `only those in view are drawn`() {
        crowd.take(snapshot(1, people = List(100 * 100) { it + 1 to it }), 0, Speed.PAUSED)
        val seen = pick(CameraView(50.5f, 50.5f, 100f, 1000, 500, 100)).map { it.to }
        val needed = (45..55).flatMap { x -> (48..52).map { y -> x to y } }
        assertTrue(seen.containsAll(needed))
        assertTrue(seen.size <= 13 * 8, "${seen.size} drawn")
        assertEquals(10_000, pick().size)
    }

    @Test
    fun `a full world gives 30,000 sprites`() {
        val s = snapshot(1)
        s.animalCount = Limits.MAX_ANIMALS
        s.humanCount = Limits.MAX_HUMANS
        crowd.take(s, 0, Speed.PAUSED)
        assertEquals(30_000, pick().size)
        assertEquals(30_000, Crowd.MOST)
    }

    @Test
    fun `at a day a second they walk from the old tile to the new one in a second`() {
        crowd.take(snapshot(1, people = listOf(1 to tile(1, 1), 2 to tile(2, 2)), animals = listOf(9 to tile(9, 9))), 0, Speed.DAY)
        // Person 1 has died and person 2 has moved into the slot
        crowd.take(snapshot(2, people = listOf(2 to tile(4, 2), 3 to tile(7, 7)), animals = listOf(9 to tile(9, 8))), 5 * second, Speed.DAY)
        assertEquals(listOf((9 to 9) to (9 to 8), (2 to 2) to (4 to 2), (7 to 7) to (7 to 7)), pick().map { it.from to it.to })
        assertEquals(0f, crowd.blend(5 * second))
        assertEquals(0.5f, crowd.blend(5 * second + second / 2), 0.001f)
        assertEquals(1f, crowd.blend(9 * second))
        assertEquals(6 * second, crowd.blendEnds)
    }

    @Test
    fun `an animal and a person with the same number are two`() {
        crowd.take(snapshot(1, people = listOf(1 to tile(1, 1)), animals = listOf(1 to tile(9, 9))), 0, Speed.DAY)
        crowd.take(snapshot(2, people = listOf(1 to tile(2, 1)), animals = listOf(1 to tile(9, 8))), 0, Speed.DAY)
        assertEquals(listOf(9 to 9, 1 to 1), pick().map { it.from })
    }

    @Test
    fun `at a week a second the walk takes a seventh of a second`() {
        crowd.take(snapshot(1, people = listOf(1 to 1)), 0, Speed.WEEK)
        crowd.take(snapshot(2, people = listOf(1 to 2)), second, Speed.WEEK)
        assertEquals(second + second / 7, crowd.blendEnds)
    }

    @Test
    fun `faster speeds, a jump in time and another world do not blend`() {
        fun fromOfSecond(speed: Speed, tick: Int, side: Int = 100): Pair<Int, Int> {
            crowd.take(snapshot(10, people = listOf(1 to 1)), 0, Speed.PAUSED)
            val next = Snapshot(side)
            next.tick = tick
            next.humanId[0] = 1
            next.humanTile[0] = 2
            next.humanCount = 1
            crowd.take(next, second, speed)
            assertEquals(if (speed == Speed.DAY && tick == 11 && side == 100) 0f else 1f, crowd.blend(second))
            return pick().single().from
        }
        assertEquals(1 to 0, fromOfSecond(Speed.DAY, 11))
        assertEquals(2 to 0, fromOfSecond(Speed.MONTH, 11))
        assertEquals(2 to 0, fromOfSecond(Speed.MAX, 11))
        assertEquals(2 to 0, fromOfSecond(Speed.PAUSED, 11))
        assertEquals(2 to 0, fromOfSecond(Speed.DAY, 400))
        assertEquals(2 to 0, fromOfSecond(Speed.DAY, 9))
        assertEquals(2 to 0, fromOfSecond(Speed.DAY, 11, side = 50))
    }

    @Test
    fun `a second snapshot of the same day does not start the walk again`() {
        crowd.take(snapshot(1, people = listOf(1 to tile(1, 1), 2 to tile(5, 5))), 0, Speed.DAY)
        crowd.take(snapshot(2, people = listOf(1 to tile(2, 1), 2 to tile(6, 5))), second, Speed.DAY)
        // Painted at once afterwards; person 2 was carried off by the player
        crowd.take(snapshot(2, people = listOf(1 to tile(2, 1), 2 to tile(50, 50))), second + 1, Speed.DAY)
        assertEquals(listOf((1 to 1) to (2 to 1), (50 to 50) to (50 to 50)), pick().map { it.from to it.to })
        assertEquals(2 * second, crowd.blendEnds)
    }

    @Test
    fun `someone on the way into the view is drawn`() {
        crowd.take(snapshot(1, people = listOf(1 to tile(0, 50))), 0, Speed.DAY)
        crowd.take(snapshot(2, people = listOf(1 to tile(99, 50))), second, Speed.DAY)
        assertEquals(1, pick(CameraView(50f, 50f, 50f, 500, 500, 100)).size)
        assertEquals(0, pick(CameraView(50f, 20f, 50f, 500, 500, 100)).size)
    }

    @Test
    fun `the density counts people and animals for each tile up to 255`() {
        val people = List(300) { it + 1 to 7 } + listOf(301 to 8)
        crowd.take(snapshot(1, people = people, animals = listOf(1000 to 8, 1001 to 8)), 0, Speed.PAUSED)
        val out = ByteArray(100 * 100 * 2) { 99 }
        crowd.density(out)
        assertArrayEquals(byteArrayOf(0, 0, -1, 0, 1, 2, 0, 0), out.copyOfRange(12, 20))
    }

    @Test
    fun `those on one tile stand apart, always in the same way`() {
        crowd.take(snapshot(1, people = List(20) { it + 1 to 7 }), 0, Speed.PAUSED)
        fun spreads() = ByteArray(Crowd.MOST * Crowd.BYTES).let { out -> List(crowd.pick(all, false, out)) { out[it * Crowd.BYTES + 6] } }
        assertTrue(spreads().toSet().size >= 15)
        assertEquals(spreads(), spreads())
    }
}
