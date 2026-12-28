package game.perpetual.app.screens.speed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import game.perpetual.app.BuildConfig
import game.perpetual.app.R
import game.perpetual.app.logging.DeviceInfo
import game.perpetual.app.session.AndroidHeatSensor
import game.perpetual.app.session.Clock
import game.perpetual.app.session.DeviceClock
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.engine.SpeedGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val WARM_UP_SECONDS = 10
private const val MEASURED_SECONDS = 60
private const val NANOS = 1_000_000_000L

/** What a run says: the figure for the screen, and the [report] for the benchmarks folder and the debug file. */
private class Told(val result: SpeedResult, val report: String)

/** The first speed gate on this phone (spec 12.5). [onResult] gets the report. Leaving the screen or the app stops a run. */
@Composable
fun SpeedScreen(onResult: (String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var run by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var told by remember { mutableStateOf<Told?>(null) }
    val running = run != null

    fun start() {
        told = null
        progress = 0f
        run = scope.launch {
            try {
                val heat = AndroidHeatSensor(context)
                told = heat.use { sensor -> withContext(Dispatchers.Default) { gate(sensor, DeviceClock) { progress = it } } }
                    .also { onResult(it.report) }
            } finally {
                run = null
            }
        }
    }

    LifecycleStartEffect(Unit) { onStopOrDispose { run?.cancel() } }
    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(stringResource(R.string.debug_speed_test), onBack)
        Text(stringResource(R.string.debug_speed_about, WARM_UP_SECONDS + MEASURED_SECONDS, SpeedGate.NEEDED_TICKS_PER_SECOND))
        val button = Modifier.fillMaxWidth().heightIn(min = TouchSize)
        if (running) {
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
            OutlinedButton({ run?.cancel() }, button) { Text(stringResource(R.string.debug_speed_stop)) }
        } else {
            Button(::start, button) { Text(stringResource(R.string.debug_speed_start)) }
        }
        told?.let {
            Text(stringResource(R.string.debug_speed_result, it.result.shown(locale)), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(if (it.result.passed) R.string.debug_speed_passed else R.string.debug_speed_failed))
            SelectionContainer { Text(it.report) }
        }
    }
}

private suspend fun gate(heat: AndroidHeatSensor, clock: Clock, onProgress: (Float) -> Unit): Told {
    val simulation = SpeedGate.simulation()
    val before = "${heat.status}, headroom ${heat.headroom()}"
    val result = timeTicks(clock, WARM_UP_SECONDS * NANOS, MEASURED_SECONDS * NANOS, simulation::step, onProgress)
    val device = DeviceInfo.ofThisPhone()
    fun figure(value: Double) = String.format(Locale.ROOT, "%.1f", value)
    val report = """
        First speed gate: ${SpeedGate.PEOPLE} stand-in people, side ${SpeedGate.SIDE}
        Mean: ${result.shown(Locale.ROOT)} ticks a second. The gate is ${SpeedGate.NEEDED_TICKS_PER_SECOND}
        Slowest tick: ${figure(result.slowestNanos / 1e6)} ms
        Measured: ${result.ticks} ticks in ${figure(result.nanos / 1e9)} s, after $WARM_UP_SECONDS s to warm up
        Thermal status before: $before
        Thermal status after: ${heat.status}
        Battery saver: ${heat.batterySaver}
        Device: ${device.model}, Android ${device.androidVersion}
        App: ${device.appVersion} ${BuildConfig.BUILD_TYPE}
        Time: ${Instant.ofEpochMilli(clock.millis()).truncatedTo(ChronoUnit.SECONDS)}
    """.trimIndent()
    return Told(result, report)
}
