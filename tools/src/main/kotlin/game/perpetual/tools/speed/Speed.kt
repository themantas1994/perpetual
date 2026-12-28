package game.perpetual.tools.speed

import game.perpetual.core.contracts.Limits
import game.perpetual.core.engine.SpeedGate
import java.util.Locale

private const val USAGE = "Usage: speed [--ticks N] [--warmup N] [--side N] [--people N]"
private const val NANOS = 1e9

/**
 * The first speed gate on a computer (spec 12.5). The figure says nothing certain about a phone: the gate is judged on one.
 * Exit code 1 if even this computer stays below the gate, 2 for a wrong option.
 */
fun speed(args: List<String>): Int {
    val options = linkedMapOf("--ticks" to 600, "--warmup" to 100, "--side" to SpeedGate.SIDE, "--people" to SpeedGate.PEOPLE)
    val known = args.chunked(2).all { pair ->
        val value = pair.getOrNull(1)?.toIntOrNull()
        if (pair[0] in options && value != null) options[pair[0]] = value
        pair[0] in options && value != null
    }
    val (ticks, warmup, side, people) = options.values.toList()
    if (!known || ticks < 1 || warmup < 0 || side !in 16..256 || people !in 0..Limits.MAX_HUMANS) {
        System.err.println(USAGE)
        return 2
    }

    val simulation = SpeedGate.simulation(SpeedGate.state(side, people))
    repeat(warmup) { simulation.step() }
    var total = 0L
    var slowest = 0L
    repeat(ticks) {
        val start = System.nanoTime()
        simulation.step()
        val taken = System.nanoTime() - start
        total += taken
        if (taken > slowest) slowest = taken
    }

    val rate = ticks * NANOS / total
    println("First speed gate: $people stand-in people, side $side, $ticks ticks after $warmup to warm up.")
    println(
        String.format(
            Locale.ROOT,
            "%.0f ticks a second (mean %.2f ms, slowest %.2f ms). The gate is %d.",
            rate,
            total / ticks / 1e6,
            slowest / 1e6,
            SpeedGate.NEEDED_TICKS_PER_SECOND,
        ),
    )
    println("Measured on the JVM of this computer, not measured on a phone.")
    return if (rate >= SpeedGate.NEEDED_TICKS_PER_SECOND) 0 else 1
}
