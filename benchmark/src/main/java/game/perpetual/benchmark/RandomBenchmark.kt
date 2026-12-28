package game.perpetual.benchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Times a part of `:core` directly, without the app. Such a test also counts the memory that each round takes. */
@RunWith(AndroidJUnit4::class)
class RandomBenchmark {
    @get:Rule
    val benchmark = BenchmarkRule()

    @Test
    fun thousandDraws() {
        val rng = createRng(seed = 1, stream = Stream.BEHAVIOUR)
        benchmark.measureRepeated { repeat(1_000) { rng.int(100) } }
    }
}
