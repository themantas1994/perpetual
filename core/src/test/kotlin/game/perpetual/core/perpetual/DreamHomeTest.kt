package game.perpetual.core.perpetual

import game.perpetual.core.contracts.Sex
import game.perpetual.core.humans.calmState
import game.perpetual.core.humans.person
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Spec 7.4: the old home a Perpetual dreams of. */
class DreamHomeTest {
    private val town = Town(s = calmState(side = 64))
    private val s = town.s

    private fun tile(x: Int, y: Int) = y * 64 + x

    private fun dreamer(age: Int = 20, perpetual: Boolean = true): Int {
        val id = s.person(Sex.F, age, tile = tile(0, 0))
        if (perpetual) town.perpetual(id)
        return id
    }

    private fun remember(id: Int, tile: Int, feeling: Int, weight: Float = 50f) {
        s.minds.getValue(id).memories += memory(0, tile, feeling, weight)
    }

    @Test
    fun `it is the tile with the most feeling in all, whatever the weights`() {
        val id = dreamer()
        remember(id, tile(3, 3), 80, weight = 100f)
        remember(id, tile(9, 9), 50, weight = 1f)
        remember(id, tile(9, 9), 50, weight = 1f)
        remember(id, tile(5, 5), 100)
        remember(id, tile(5, 5), -60)

        assertEquals(tile(9, 9), dreamHome(s, id))
        // Asked again, with what the last call left behind cleared
        assertEquals(tile(9, 9), dreamHome(s, id))
    }

    @Test
    fun `one dreamer's feelings do not reach the next one's dream`() {
        val a = dreamer()
        val b = dreamer()
        remember(a, tile(5, 5), 90)
        remember(b, tile(7, 7), 20)
        remember(b, tile(5, 5), 5)

        assertEquals(tile(5, 5), dreamHome(s, a))
        assertEquals(tile(7, 7), dreamHome(s, b))
    }

    @Test
    fun `between equal tiles, the one remembered first`() {
        val a = dreamer()
        val b = dreamer()
        remember(a, tile(9, 9), 40)
        remember(a, tile(3, 3), 40)
        remember(b, tile(3, 3), 40)
        remember(b, tile(9, 9), 40)

        assertEquals(tile(9, 9), dreamHome(s, a))
        assertEquals(tile(3, 3), dreamHome(s, b))
    }

    @Test
    fun `no dream without a good memory`() {
        val id = dreamer()
        assertEquals(-1, dreamHome(s, id))
        remember(id, tile(3, 3), -10)
        remember(id, tile(4, 4), 0)
        remember(id, -1, 90)

        assertEquals(-1, dreamHome(s, id))
    }

    @Test
    fun `only from the age of 12, only for a Perpetual, and only within 40 tiles`() {
        val young = dreamer(age = 11)
        val twelve = dreamer(age = 12)
        val ordinary = dreamer(perpetual = false)
        val near = dreamer()
        val far = dreamer()
        for (id in listOf(young, twelve, ordinary)) remember(id, tile(10, 10), 50)
        remember(near, tile(40, 2), 50)
        remember(far, tile(2, 41), 50)

        assertEquals(-1, dreamHome(s, young))
        assertEquals(tile(10, 10), dreamHome(s, twelve))
        assertEquals(-1, dreamHome(s, ordinary))
        assertEquals(tile(40, 2), dreamHome(s, near))
        assertEquals(-1, dreamHome(s, far))
        assertEquals(-1, dreamHome(s, 9_999))
    }

    @Test
    fun `a world of another size does not trip over the last one`() {
        val id = dreamer()
        remember(id, tile(30, 30), 50)
        assertEquals(tile(30, 30), dreamHome(s, id))

        val small = Town()
        val other = small.s.person()
        small.perpetual(other)
        small.s.minds.getValue(other).memories += memory(0, 17, 5)

        assertEquals(17, dreamHome(small.s, other))
        assertEquals(tile(30, 30), dreamHome(s, id))
    }
}
