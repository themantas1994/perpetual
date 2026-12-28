package game.perpetual.core.humans

import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tol
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class GenesTest {
    private fun genesOf(trait: Float, maxAge: Float = 120f, look: Float = 0.5f, oxygenMin: Float = 3f): Genes = Genes(
        traits = FloatArray(8) { trait },
        looks = FloatArray(6) { look },
        maxAgeYears = maxAge,
        tolerance = floatArrayOf(3.5f, 8.5f, oxygenMin, 3f, 3f),
    )

    /** T-HUM-1, founders: 10,000 draws keep the maximum age in 108 to 132 and the traits and looks in 0 to 1. */
    @Test
    fun `10,000 founders have maximum age 108 to 132 and traits and looks 0 to 1`() {
        val rng = createRng(seed = 11, stream = Stream.LIFECYCLE)
        repeat(10_000) {
            val genes = randomGenes(rng)
            assertEquals(8, genes.traits.size)
            assertEquals(6, genes.looks.size)
            assertEquals(5, genes.tolerance.size)
            assertTrue(genes.maxAgeYears in 108f..132f, "maximum age ${genes.maxAgeYears}")
            assertTrue(genes.traits.all { it in 0f..1f }, "traits ${genes.traits.toList()}")
            assertTrue(genes.looks.all { it in 0f..1f }, "looks ${genes.looks.toList()}")
        }
    }

    /** The founders' tolerances start at the values of spec 4.2, each moved by normal(0, 0.1). */
    @Test
    fun `founder tolerances average to their starting values`() {
        val rng = createRng(seed = 14, stream = Stream.LIFECYCLE)
        val start = doubleArrayOf(3.5, 8.5, 3.0, 3.0, 3.0)
        val sums = DoubleArray(5)
        repeat(10_000) {
            val tolerance = randomGenes(rng).tolerance
            for (i in 0 until 5) sums[i] += tolerance[i]
        }
        for (i in 0 until 5) assertTrue(abs(sums[i] / 10_000 - start[i]) < 0.01, "tolerance $i averages ${sums[i] / 10_000}")
    }

    /** T-HUM-2, genes: 10,000 people, no two with an equal gene set. */
    @Test
    fun `10,000 people have no two equal gene sets`() {
        val rng = createRng(seed = 12, stream = Stream.LIFECYCLE)
        val seen = HashSet<List<Float>>()
        repeat(10_000) {
            val genes = randomGenes(rng)
            val key = genes.traits.toList() + genes.looks.toList() + genes.maxAgeYears + genes.tolerance.toList()
            assertTrue(seen.add(key), "a gene set repeats")
        }
    }

    @Test
    fun `the same seed gives the same founders`() {
        val first = randomGenes(createRng(seed = 5, stream = Stream.LIFECYCLE))
        val second = randomGenes(createRng(seed = 5, stream = Stream.LIFECYCLE))
        assertEquals(first.traits.toList(), second.traits.toList())
        assertEquals(first.looks.toList(), second.looks.toList())
        assertEquals(first.maxAgeYears, second.maxAgeYears)
        assertEquals(first.tolerance.toList(), second.tolerance.toList())
    }

    /** T-HUM-1, children: the average child is within 0.05 of the parents' average, over 10,000 pairs. */
    @Test
    fun `10,000 children have traits and looks within 0_05 of their parents' average`() {
        val rng = createRng(seed = 13, stream = Stream.LIFECYCLE)
        val traitSums = DoubleArray(8)
        val lookSums = DoubleArray(6)
        repeat(10_000) {
            val a = randomGenes(rng)
            val b = randomGenes(rng)
            val child = inheritGenes(a, b, rng)
            for (i in 0 until 8) traitSums[i] += child.traits[i] - (a.traits[i] + b.traits[i]) / 2.0
            for (i in 0 until 6) lookSums[i] += child.looks[i] - (a.looks[i] + b.looks[i]) / 2.0
        }
        traitSums.forEachIndexed { i, sum -> assertTrue(abs(sum / 10_000) <= 0.05, "trait $i differs by ${sum / 10_000}") }
        lookSums.forEachIndexed { i, sum -> assertTrue(abs(sum / 10_000) <= 0.05, "look $i differs by ${sum / 10_000}") }
    }

    /** The child's maximum age is the parents' average with normal(0, 3) added, clamped to 108 to 132. */
    @Test
    fun `a child's maximum age is near the parents' average and stays 108 to 132`() {
        val rng = createRng(seed = 15, stream = Stream.LIFECYCLE)
        val a = genesOf(trait = 0.5f, maxAge = 120f)
        val b = genesOf(trait = 0.5f, maxAge = 120f)
        var total = 0.0
        repeat(10_000) {
            val child = inheritGenes(a, b, rng)
            assertTrue(child.maxAgeYears in 108f..132f, "maximum age ${child.maxAgeYears}")
            total += child.maxAgeYears
        }
        assertTrue(abs(total / 10_000 - 120.0) < 0.1, "average maximum age ${total / 10_000}")
    }

    /** Parents at the edges of their ranges: the child is still inside them. */
    @Test
    fun `children of parents at the edges stay inside their ranges`() {
        val rng = createRng(seed = 16, stream = Stream.LIFECYCLE)
        val top = genesOf(trait = 1f, maxAge = 132f, look = 1f)
        val bottom = genesOf(trait = 0f, maxAge = 108f, look = 0f)
        repeat(10_000) {
            for (child in listOf(inheritGenes(top, top, rng), inheritGenes(top, bottom, rng), inheritGenes(bottom, bottom, rng))) {
                assertTrue(child.traits.all { it in 0f..1f }, "traits ${child.traits.toList()}")
                assertTrue(child.looks.all { it in 0f..1f }, "looks ${child.looks.toList()}")
                assertTrue(child.maxAgeYears in 108f..132f, "maximum age ${child.maxAgeYears}")
            }
        }
    }

    /** Spec 3.4 rule, as used for people in 4.2: each tolerance is the parents' average with a change of at most 0.2. */
    @Test
    fun `child tolerances stay within 0_2 of the parents' average, and oxygen minimum stays 3`() {
        val rng = createRng(seed = 17, stream = Stream.LIFECYCLE)
        val a = genesOf(trait = 0.5f, oxygenMin = 2.5f)
        val b = genesOf(trait = 0.5f, oxygenMin = 2.0f)
        repeat(10_000) {
            val child = inheritGenes(a, b, rng)
            for (i in 0 until 5) {
                if (i == Tol.OXYGEN_MIN.ordinal) {
                    assertEquals(3f, child.tolerance[i])
                } else {
                    val average = (a.tolerance[i] + b.tolerance[i]) / 2
                    assertTrue(abs(child.tolerance[i] - average) <= 0.2f + 1e-5f, "tolerance $i is ${child.tolerance[i]}")
                }
            }
        }
    }

    @Test
    fun `appearance keys follow the six looks in their fixed order and bands`() {
        assertEquals(
            listOf("skin_pale", "hair_colour_medium", "hair_curl_curly", "eye_colour_blue", "height_tall", "build_slight"),
            appearanceKeys(floatArrayOf(0.1f, 0.5f, 0.9f, 0.2f, 0.95f, 0f)),
        )
    }

    @Test
    fun `appearance bands change at one third and two thirds`() {
        assertEquals("skin_pale", appearanceKeys(floatArrayOf(0.33f, 0f, 0f, 0f, 0f, 0f))[0])
        assertEquals("skin_medium", appearanceKeys(floatArrayOf(0.34f, 0f, 0f, 0f, 0f, 0f))[0])
        assertEquals("skin_medium", appearanceKeys(floatArrayOf(0.66f, 0f, 0f, 0f, 0f, 0f))[0])
        assertEquals("skin_dark", appearanceKeys(floatArrayOf(0.67f, 0f, 0f, 0f, 0f, 0f))[0])
    }

    @Test
    fun `the top and bottom values give the top and bottom bands`() {
        assertEquals(
            listOf("skin_dark", "hair_colour_dark", "hair_curl_curly", "eye_colour_brown", "height_tall", "build_stocky"),
            appearanceKeys(FloatArray(6) { 1f }),
        )
        assertEquals(
            listOf("skin_pale", "hair_colour_light", "hair_curl_straight", "eye_colour_blue", "height_short", "build_slight"),
            appearanceKeys(FloatArray(6) { 0f }),
        )
    }

    @Test
    fun `appearance keys need exactly six looks`() {
        assertThrows(IllegalArgumentException::class.java) { appearanceKeys(FloatArray(5) { 0.5f }) }
    }
}
