package game.perpetual.app.screens.help

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import game.perpetual.app.screens.newworld.NewWorldForm
import kotlin.math.abs

/** The first world of spec 10.12. */
const val FIRST_SEED = 20260101L
const val FIRST_SIDE = 128

/** The form that makes the first world; everything else is the default of a new world. */
fun firstWorldForm(name: String) = NewWorldForm(name = name, seed = FIRST_SEED.toString(), side = FIRST_SIDE)

/** The six steps of spec 10.12, in order. */
enum class TourStep { LOOK, TAP, TIME, WATER, AIR, PIN }

/** Where the camera looks. */
data class ViewAt(val x: Float, val y: Float, val scale: Float)

/** What the world screen shows now. [person]: one is in the inspector. [pinned]: a Perpetual is pinned. */
class Seen(val view: ViewAt?, val person: Boolean, val running: Boolean, val oxygen: Float?, val pinned: Boolean)

private const val SHIFT = 0.5f
private const val ZOOMED = 0.05f
private const val OXYGEN_STEP = 0.05f

/**
 * Where the player is in the first steps. Only what the present step asks for counts. Main thread only.
 */
@Stable
class Tour {
    private var index by mutableIntStateOf(0)

    /** Null when the tour is over. */
    val step: TourStep? get() = TourStep.entries.getOrNull(index)

    /** In [TourStep.AIR]: the oxygen was lowered, and now it is to be put back. */
    var lowered by mutableStateOf(false)
        private set

    private var start: ViewAt? = null
    private var moved = false
    private var zoomed = false
    private var oxygenAt: Float? = null

    fun see(seen: Seen) {
        when (step) {
            TourStep.LOOK -> look(seen.view ?: return)

            TourStep.TAP -> if (seen.person) skip()

            TourStep.TIME -> if (seen.running) skip()

            TourStep.AIR -> air(seen.oxygen ?: return)

            TourStep.PIN -> if (seen.pinned) skip()

            // Told by [painted]
            TourStep.WATER, null -> Unit
        }
    }

    /** The player painted water. */
    fun painted() {
        if (step == TourStep.WATER) skip()
    }

    fun skip() {
        if (step != null) index++
    }

    fun restart() {
        index = 0
        lowered = false
        start = null
        moved = false
        zoomed = false
        oxygenAt = null
    }

    private fun look(view: ViewAt) {
        val from = start ?: view.also { start = it }
        moved = moved || abs(view.x - from.x) > SHIFT || abs(view.y - from.y) > SHIFT
        zoomed = zoomed || abs(view.scale / from.scale - 1f) > ZOOMED
        if (moved && zoomed) skip()
    }

    private fun air(oxygen: Float) {
        val from = oxygenAt ?: oxygen.also { oxygenAt = it }
        if (oxygen < from - OXYGEN_STEP) {
            lowered = true
        } else if (lowered) {
            skip()
        }
    }

    /** What a rotation, or a look at another screen, keeps. The start of the drag is measured anew. */
    fun save(): List<Float> = listOf(index.toFloat(), if (lowered) 1f else 0f, oxygenAt ?: Float.NaN)

    companion object {
        fun restore(kept: List<Float>) = Tour().apply {
            index = kept[0].toInt()
            lowered = kept[1] > 0f
            oxygenAt = kept[2].takeUnless { it.isNaN() }
        }

        val Saver = Saver<Tour, FloatArray>(save = { it.save().toFloatArray() }, restore = { restore(it.toList()) })
    }
}
