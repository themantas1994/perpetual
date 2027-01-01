package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.fill
import game.perpetual.core.world.flow
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What people have seen, handled and met (spec 5.2, 5.4). */
class ExposuresTest {
    private fun SimState.seen() = humans.bestSeen.copyOf(18).map { it.toInt() }

    private fun SimState.handled() = humans.bestHandled.copyOf(18).map { it.toInt() }

    private fun senses(vararg values: Pair<Int, Int>) = List(18) { i -> values.toMap()[i] ?: 0 }

    private fun state(patch: SimState.() -> Unit = {}) = makeState(side = 24) {
        makeHuman()
        patch()
    }

    @Test
    fun `looking round notes the best of each property and deposit within 3 tiles`() {
        val s = state {
            paint(addMaterial(6f, 7f, 1.5f, 2.3f, 0.4f, Deposit.COPPER to 7f, Deposit.URANIUM to 5f), tile(15, 15))
            paint(addMaterial(9f, 1f, 0f), tile(9, 9))
            paint(addMaterial(10f, 10f, 10f, 10f, 10f, Deposit.TIN to 10f), tile(16, 12), tile(12, 8))
        }
        lookAround(s, 0)
        // Hardness 9 of one, edge 7 of the other, and 6 in the better of the two for both at once; loam gives fertility 7
        assertEquals(senses(0 to 90, 1 to 70, 2 to 70, 3 to 23, 4 to 4, 5 to 70, 16 to 50, 17 to 60), s.seen())
        assertEquals(senses(0 to 20, 2 to 70), s.handled())
    }

    @Test
    fun `the best ever stays, whatever is seen later`() {
        val s = state()
        val rock = s.addMaterial(8f, 3f, 0f)
        s.fill(rock)
        lookAround(s, 0)
        s.fill(0)
        lookAround(s, 0)
        assertEquals(senses(0 to 80, 1 to 30, 2 to 70, 17 to 30), s.seen())
        assertEquals(s.seen(), s.handled())
    }

    @Test
    fun `mining takes from what a deposit shows, and a richer tile of the same kind still counts`() {
        val s = state {
            fill(addMaterial(deposits = arrayOf(Deposit.IRON to 8f)))
            world.mined.fill(50)
        }
        lookAround(s, 0)
        assertEquals(40, s.seen()[8])
        s.world.mined[s.tile(14, 14)] = 25
        lookAround(s, 0)
        assertEquals(60, s.seen()[8])
        s.world.mined[s.tile(9, 9)] = 0
        lookAround(s, 0)
        assertEquals(80, s.seen()[8])
        assertEquals(40, s.handled()[8])
    }

    @Test
    fun `land under water is neither seen nor handled, and the map ends at its edge`() {
        val s = state {
            fill(addMaterial(9f, 9f, 9f))
            flow(addBody(), *IntArray(world.tiles) { it })
        }
        lookAround(s, 0)
        handle(s, 0, 3)
        assertEquals(senses(), s.seen())
        assertEquals(senses(), s.handled())
        s.humans.tile[0] = s.world.tiles - 1
        s.world.water[s.tile(19, 23)] = 0
        s.world.water[s.tile(0, 23)] = 0
        lookAround(s, 0)
        assertEquals(senses(), s.seen())
        s.world.water[s.tile(20, 20)] = 0
        lookAround(s, 0)
        assertEquals(90, s.seen()[0])
    }

    @Test
    fun `every material counts, also those with an id past 64 and past 127`() {
        for (id in listOf(1, 63, 64, 65, 127, 128, 191, 199)) {
            val s = state { while (world.materials.size < 200) addMaterial() }
            s.world.materials[id].hardness = 9f
            // The id 64 lower is nearer the top left, so it is looked at first
            if (id >= 64) s.paint(id - 64, s.tile(10, 10))
            s.paint(id, s.tile(13, 13))
            lookAround(s, 0)
            assertEquals(90, s.seen()[0], "material $id")
        }
    }

    @Test
    fun `working a tile handles its land, wherever it is`() {
        val s = state { paint(addMaterial(7f, 0f, 0f, deposits = arrayOf(Deposit.COAL to 8f)), tile(0, 0)) }
        handle(s, 0, 0)
        assertEquals(senses(0 to 70, 13 to 80), s.handled())
        assertEquals(senses(), s.seen())
    }

    @Test
    fun `strangers are met once each, on both sides`() {
        val s = state { repeat(2) { makeHuman() } }
        meet(s, 0, 1)
        meet(s, 1, 0)
        meet(s, 0, 1)
        meet(s, 2, 0)
        val met = List(3) { s.humans.experience[it * 10 + Counter.STRANGERS_MET.ordinal].toInt() }
        assertEquals(listOf(2, 1, 1), met)
        meet(s, 1, 1)
        assertEquals(1, s.humans.experience[10 + Counter.STRANGERS_MET.ordinal])
        // The person in slot 2 has id 3, and the first has met ids 2 and 3
        assertArrayEquals(longArrayOf(0b1100, 0, 0, 0, 0, 0, 0, 0), s.humans.met.copyOf(8))
    }

    // ---- What a node asks for

    private fun treeOf(vararg exposure: Exposure) = TechTree(
        listOf(
            TechNode(
                0, "it", "It", 0, IntArray(0), emptyList(), exposure.toList(), IntArray(0), IntArray(0), IntArray(0), true, 2, 1f,
            ),
        ),
        emptyList(),
        emptyList(),
        2,
    )

    private fun isExposed(vararg exposure: Exposure, patch: SimState.() -> Unit): Boolean {
        val s = makeState(side = 24, tree = treeOf(*exposure)) {
            makeHuman()
            patch()
        }
        return NodeRules(s.tree).isExposed(s.humans, 0, 0)
    }

    @Test
    fun `both properties must be in one material`() {
        val both = Exposure.MaterialSeen(handled = true, min = mapOf("hardness" to 6f, "edge" to 6f))
        fun handled(vararg land: Pair<Float, Float>) = isExposed(both) {
            for ((i, kind) in land.withIndex()) {
                paint(addMaterial(kind.first, kind.second), i)
                handle(this, 0, i)
            }
        }
        assertFalse(handled(9f to 5f, 5f to 9f))
        assertFalse(handled(5.99f to 6f))
        assertTrue(handled(6f to 6f))
        assertTrue(handled(5f to 9f, 7f to 9f))
    }

    @Test
    fun `seen is within 3 tiles, handled is under the feet or the hands`() {
        val hard = mapOf("hardness" to 5f)
        fun meets(handled: Boolean, x: Int) = isExposed(Exposure.MaterialSeen(handled, hard)) {
            paint(addMaterial(5f), tile(12 + x, 12))
            lookAround(this, 0)
        }
        assertEquals(listOf(true, true, false), listOf(0, 3, 4).map { meets(handled = false, it) })
        assertEquals(listOf(true, false, false), listOf(0, 1, 4).map { meets(handled = true, it) })
        assertTrue(
            isExposed(Exposure.MaterialSeen(handled = false, min = hard)) {
                paint(addMaterial(5f), 0)
                handle(this, 0, 0)
            },
            "what was worked was seen too",
        )
    }

    @Test
    fun `any of the listed deposits will do, at its effective richness`() {
        val ore = Exposure.DepositSeen(handled = false, anyOf = listOf(Deposit.COPPER, Deposit.TIN), min = 3f)
        fun meets(deposit: Deposit, richness: Float, mined: Int = 0) = isExposed(ore) {
            fill(addMaterial(deposits = arrayOf(deposit to richness)))
            world.mined.fill(mined.toByte())
            lookAround(this, 0)
        }
        assertTrue(meets(Deposit.TIN, 3f))
        assertTrue(meets(Deposit.COPPER, 6f, mined = 50))
        assertFalse(meets(Deposit.COPPER, 6f, mined = 51))
        assertFalse(meets(Deposit.LEAD, 9f))
        assertFalse(
            isExposed(ore.copy(handled = true)) {
                paint(addMaterial(deposits = arrayOf(Deposit.TIN to 9f)), tile(13, 12))
                lookAround(this, 0)
            },
        )
    }

    @Test
    fun `years are kept in days, other counts are as they are`() {
        fun meets(counter: Counter, atLeast: Int, value: Int) = isExposed(Exposure.Experience(counter.ordinal, atLeast)) {
            humans.experience[counter.ordinal] = value.toShort()
        }
        assertFalse(meets(Counter.GROUP_YEARS, 3, 3 * 365 - 1))
        assertTrue(meets(Counter.GROUP_YEARS, 3, 3 * 365))
        assertFalse(meets(Counter.CROWDED_LIVING, 1, 364))
        assertTrue(meets(Counter.CROWDED_LIVING, 1, 365))
        assertFalse(meets(Counter.DEATHS_SEEN, 3, 2))
        assertTrue(meets(Counter.DEATHS_SEEN, 3, 3))
    }

    @Test
    fun `every one of several exposures is needed`() {
        val several = arrayOf(Exposure.PhenomenonSeen(3), Exposure.PhenomenonSeen(55), Exposure.Did(0, 5))
        fun meets(seen: Long, eaten: Int) = isExposed(*several) {
            humans.phenomena[0] = seen
            humans.did[0] = eaten.toShort()
        }
        val both = (1L shl 3) or (1L shl 55)
        assertTrue(meets(both, 5))
        assertFalse(meets(both, 4))
        assertFalse(meets(1L shl 3, 5))
        assertFalse(meets(1L shl 55, 5))
    }
}
