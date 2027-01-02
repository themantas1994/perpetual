package game.perpetual.app.screens.newworld

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.slotFor
import game.perpetual.app.ui.uniqueName
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.WorldSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the player has chosen, with the defaults of spec 2.11. */
data class NewWorldForm(
    val name: String,
    val seed: String,
    val side: Int = 192,
    val blank: Boolean = false,
    val seaLevel: Float = 0.45f,
    val latitude: Float = 2f,
    val richness: Float = 1f,
    val air: Air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f),
    val founders: Int = 30,
    val perpetuals: Int = 2,
) {
    val valid: Boolean get() = name.isNotBlank() && seed.toLongOrNull() != null

    fun spec(): WorldSpec? {
        val number = seed.toLongOrNull() ?: return null
        // Nobody could live on a blank world before the player has painted it
        val people = if (blank) 0 else founders
        return WorldSpec(number, side, seaLevel, latitude, richness, air, people, minOf(perpetuals, people), blank)
    }

    /** The part of the form that the preview shows: the air and the people change nothing of the land. */
    fun land(): WorldSpec? = spec()?.copy(air = Air(0f, 0f, 0f, 0f, 0f), founders = 0, perpetualFounders = 0)
}

const val MAX_FOUNDERS = 60
private const val PREVIEW_DELAY_MS = 300L
private const val WATER_COLOUR = 0xFF3B74C9.toInt()
private const val SEA_COLOUR = 0xFF1F4E8C.toInt()

/** The deposits that some land tile holds. */
fun depositsIn(state: SimState): Set<Deposit> {
    val world = state.world
    val present = BooleanArray(world.materials.size)
    for (t in 0 until world.tiles) if (world.water[t] == 0.toByte()) present[world.material[t].toInt() and 0xFF] = true
    return Deposit.entries.filterTo(mutableSetOf()) { d -> world.materials.any { present[it.id] && it.deposits[d.ordinal] > 0f } }
}

/** One 0xAARRGGBB per tile: the colour of the land, or a blue for water. */
fun previewColours(state: SimState): IntArray {
    val world = state.world
    return IntArray(world.tiles) { t ->
        val body = world.water[t].toInt() and 0xFF
        if (body == 0) {
            world.materials[world.material[t].toInt() and 0xFF].colour
        } else if ((world.body(body)?.salt ?: 0f) >= 6f) {
            SEA_COLOUR
        } else {
            WATER_COLOUR
        }
    }
}

class Preview(val side: Int, val colours: IntArray, val deposits: Set<Deposit>)

/**
 * The New World screen's state (spec 10.3). The finished world is started and saved, and its slot appears in [createdSlot].
 * It has to outlive a rotation, because creating takes a while.
 */
@Stable
class NewWorldState(
    private val session: SimSession,
    private val maker: WorldMaker,
    private val scope: CoroutineScope,
    initial: NewWorldForm,
) {
    var form by mutableStateOf(initial)
        private set
    var preview by mutableStateOf<Preview?>(null)
        private set
    var creating by mutableStateOf(false)
        private set

    /** 0 to 1 while [creating], or null as long as it cannot be told. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    /** Why the world that is open could not be saved, so that it stays and the new one was not started. */
    var refused by mutableStateOf<SaveOutcome.Failed?>(null)
        private set
    var createdSlot by mutableStateOf<String?>(null)
        private set

    /** True while giving up leaves everything as it was: until the new world takes the place of the open one. */
    var canCancel by mutableStateOf(false)
        private set

    /** The land that [preview] shows. */
    private var drawn: WorldSpec? = null
    private var drawing: Job? = null
    private var making: Job? = null

    /** Draws the preview, unless it shows this land already or is on its way. */
    fun start() {
        if (drawing == null && (preview == null || drawn != form.land())) draw()
    }

    fun change(edit: (NewWorldForm) -> NewWorldForm) {
        if (creating) return
        val before = form.land()
        form = edit(form)
        failed = false
        refused = null
        if (form.land() != before) draw()
    }

    fun create() {
        val spec = form.spec()
        if (creating || !form.valid || spec == null) return
        creating = true
        canCancel = true
        failed = false
        refused = null
        progress = null
        drawing?.cancel()
        drawing = null
        val name = form.name.trim()
        making = scope.launch {
            try {
                val state = maker.create(spec) { progress = it }
                state.name = uniqueName(name, state.spec.seed, session.slots())
                val slot = slotFor(state.name, state.spec.seed)
                canCancel = false
                session.start(state)
                if (session.query { s, _ -> s !== state }) {
                    refused = session.status.first { it.saveFailed != null }.saveFailed
                } else {
                    // If this fails the world is open all the same. The next autosave tries again and says so if it fails too
                    session.save(slot)
                    createdSlot = slot
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                creating = false
                canCancel = false
                // Back at the form, whose preview may not have been drawn since the last change
                if (createdSlot == null) start()
            }
        }
    }

    /** Gives up the world that is being made, if it is not too late, and goes back to the form. */
    fun cancel() {
        if (canCancel) making?.cancel()
    }

    /** The screen has gone on to the new world. */
    fun consumeCreated() {
        createdSlot = null
    }

    private fun draw() {
        drawing?.cancel()
        val spec = form.spec() ?: return
        drawing = scope.launch {
            delay(PREVIEW_DELAY_MS)
            try {
                val state = maker.preview(spec)
                preview = Preview(state.world.side, previewColours(state), depositsIn(state))
                drawn = form.land()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                preview = null
                failed = true
            }
        }
    }
}
