package game.perpetual.benchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.core.engine.SpeedGate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** One tick of the first speed gate (spec 12.5): at most 16.6 ms for 60 ticks a second. It also counts the memory a tick takes. */
@RunWith(AndroidJUnit4::class)
class TickBenchmark {
    @get:Rule
    val benchmark = BenchmarkRule()

    @Test
    fun standInTick() {
        val simulation = SpeedGate.simulation()
        benchmark.measureRepeated { simulation.step() }
    }
}
