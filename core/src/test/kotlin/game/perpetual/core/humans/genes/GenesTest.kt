package game.perpetual.core.humans

import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Tol
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.sqrt

class GenesTest {
    private fun genesOf(trait: Float, maxAge: Float = 120f, look: Float = 0.5f, oxygenMin: Float = 3f): Genes = Genes(
        traits = FloatArray(8) { trait },
        looks = FloatArray(6) { look },
        maxAgeYears = maxAge,
        tolerance = floatArrayOf(3.5f, 8.5f, oxygenMin, 3f, 3f),
    )

    /**
     * Two parents well away from the founders' means (traits 0.5, age 120, tolerances 3.5, 8.5, 3, 3, 3), so that a child
     * which is drawn fresh, or copies one parent, fails the average checks below. Ages are 126 and 122: with the clamp at 132,
     * a pair averaging near 128 would shift the child average by more than the 0.05 being checked.
     */
    private val parentA = Genes(
        traits = FloatArray(8) { 0.9f },
        looks = FloatArray(6) { 0.9f },
        maxAgeYears = 126f,
        tolerance = floatArrayOf(4.0f, 9.5f, 3f, 1.0f, 5.0f),
    )
    private val parentB = Genes(
        traits = FloatArray(8) { 0.7f },
        looks = FloatArray(6) { 0.7f },
        maxAgeYears = 122f,
        tolerance = floatArrayOf(4.4f, 9.1f, 3f, 1.6f, 5.6f),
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

    /**
     * Founders' traits and looks are normal(0.5, 0.15) and maximum age is normal(120, 5) clamped to 108 to 132. The clamp
     * removes about 0.2 % of the age tail on each side, so the expected spread is 4.93, not 5 (5 × sqrt(0.9705)).
     */
    @Test
    fun `10,000 founders have traits and looks averaging 0_5 with spread 0_15, and ages averaging 120 with spread 4_93`() {
        val rng = createRng(seed = 22, stream = Stream.LIFECYCLE)
        val n = 50_000
        val traitValues = DoubleArray(n * 14)
        val ageValues = DoubleArray(n)
        repeat(n) { i ->
            val genes = randomGenes(rng)
            for (j in 0 until 8) traitValues[i * 14 + j] = genes.traits[j].toDouble()
            for (j in 0 until 6) traitValues[i * 14 + 8 + j] = genes.looks[j].toDouble()
            ageValues[i] = genes.maxAgeYears.toDouble()
        }
        assertTrue(abs(traitValues.average() - 0.5) < 0.01, "trait and look mean ${traitValues.average()}")
        assertTrue(abs(spread(traitValues) - 0.15) < 0.01, "trait and look spread ${spread(traitValues)}")
        assertTrue(abs(ageValues.average() - 120.0) < 0.1, "age mean ${ageValues.average()}")
        assertTrue(abs(spread(ageValues) - 4.93) < 0.15, "age spread ${spread(ageValues)}")
    }

    /** The founders' tolerances start at the values of spec 4.2. Oxygen minimum is exactly 3 and is not drawn (ruling). */
    @Test
    fun `founder tolerances average to their starting values, and oxygen minimum is exactly 3`() {
        val rng = createRng(seed = 14, stream = Stream.LIFECYCLE)
        val start = doubleArrayOf(3.5, 8.5, 3.0, 3.0, 3.0)
        val sums = DoubleArray(5)
        repeat(10_000) {
            val tolerance = randomGenes(rng).tolerance
            assertEquals(3f, tolerance[Tol.OXYGEN_MIN.ordinal])
            for (i in 0 until 5) sums[i] += tolerance[i]
        }
        for (i in listOf(Tol.WARMTH_MIN.ordinal, Tol.WARMTH_MAX.ordinal, Tol.POISON_MAX.ordinal, Tol.SALT_MAX.ordinal)) {
            assertTrue(abs(sums[i] / 10_000 - start[i]) < 0.01, "tolerance $i averages ${sums[i] / 10_000}")
        }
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

    /**
     * T-HUM-1, children, with fixed parents: the average child is within 0.05 of the parents' average for every trait, look,
     * tolerance and the maximum age. A child drawn fresh (average 0.5, age 120) or a copy of one parent misses these.
     */
    @Test
    fun `children of fixed parents average within 0_05 of the parents' average`() {
        val rng = createRng(seed = 13, stream = Stream.LIFECYCLE)
        val n = 50_000
        val traitSums = DoubleArray(8)
        val lookSums = DoubleArray(6)
        val toleranceSums = DoubleArray(5)
        var ageSum = 0.0
        repeat(n) {
            val child = inheritGenes(parentA, parentB, rng)
            for (i in 0 until 8) traitSums[i] += child.traits[i]
            for (i in 0 until 6) lookSums[i] += child.looks[i]
            for (i in 0 until 5) toleranceSums[i] += child.tolerance[i]
            ageSum += child.maxAgeYears
        }
        traitSums.forEachIndexed { i, sum -> assertTrue(abs(sum / n - 0.8) <= 0.05, "trait $i averages ${sum / n}") }
        lookSums.forEachIndexed { i, sum -> assertTrue(abs(sum / n - 0.8) <= 0.05, "look $i averages ${sum / n}") }
        val toleranceAverage = doubleArrayOf(4.2, 9.3, 3.0, 1.3, 5.3)
        toleranceSums.forEachIndexed { i, sum ->
            assertTrue(abs(sum / n - toleranceAverage[i]) <= 0.05, "tolerance $i averages ${sum / n}")
        }
        assertTrue(abs(ageSum / n - 124.0) <= 0.05, "age averages ${ageSum / n}")
    }

    /** Spec 4.2: child traits and looks are the average plus normal(0, 0.08); tolerances plus normal(0, 0.05); age plus normal(0, 3). */
    @Test
    fun `children of fixed parents spread as their rule says`() {
        val rng = createRng(seed = 18, stream = Stream.LIFECYCLE)
        val n = 50_000
        val traits = DoubleArray(n)
        val ages = DoubleArray(n)
        repeat(n) { i ->
            val child = inheritGenes(parentA, parentB, rng)
            traits[i] = child.traits[0].toDouble()
            ages[i] = child.maxAgeYears.toDouble()
        }
        assertTrue(abs(spread(traits) - 0.08) < 0.01, "trait spread ${spread(traits)}")
        assertTrue(abs(spread(ages) - 3.0) < 0.15, "age spread ${spread(ages)}")
    }

    /** The child's traits are kept in 0 to 1, its maximum age in 108 to 132, with parents at the edges. */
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

    /** Population standard deviation. */
    private fun spread(values: DoubleArray): Double {
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    }
}
