package game.perpetual.app.screens.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.freeSlot
import game.perpetual.app.ui.homeSlot
import game.perpetual.core.save.SaveError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.InputStream

/** What the player has to see before, or instead of, a world opening. */
sealed interface LoadProblem {
    /** The world is loaded, without [lines] (spec 9.7). */
    class Dropped(val lines: List<String>, val slot: String) : LoadProblem

    class Failed(val reason: SaveError, val hasBackup: Boolean) : LoadProblem
}

/** The newest save that can be read, which "Continue" opens. [saves] are the newest first. */
fun continueSlot(saves: List<SaveSlot>): SaveSlot? = saves.firstOrNull { it.header != null }

/** Opens saved and imported worlds. [onOpen] gets the slot that the open world is saved to. */
@Stable
class WorldLoader(private val session: SimSession, private val scope: CoroutineScope, private val onOpen: (String) -> Unit) {
    var problem by mutableStateOf<LoadProblem?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    private var last: SaveSlot? = null

    fun load(save: SaveSlot) = load(save, backup = false)

    fun loadBackup() {
        last?.let { load(it, backup = true) }
    }

    fun import(open: () -> InputStream?) = run {
        val input = open()
        if (input == null) {
            problem = LoadProblem.Failed(SaveError.IO, hasBackup = false)
            return@run
        }
        finish(input.use { session.import(it) }) { keep() }
    }

    // An imported world is only in memory: it gets a slot of its own at once
    private suspend fun keep(): String? {
        val (name, seed) = session.query { s, _ -> s.name to s.spec.seed }
        val slot = freeSlot(name, seed, session.slots())
        val saved = session.save(slot)
        if (saved !is SaveOutcome.Failed) return slot
        session.stop()
        problem = LoadProblem.Failed(saved.reason, hasBackup = false)
        return null
    }

    /** Goes on to the world after [LoadProblem.Dropped] was read. */
    fun accept() {
        val slot = (problem as? LoadProblem.Dropped)?.slot
        problem = null
        if (slot != null) onOpen(slot)
    }

    fun dismiss() {
        problem = null
    }

    private fun load(save: SaveSlot, backup: Boolean) = run {
        last = save
        finish(session.load(save.slot, backup)) { homeSlot(save, session.slots()) }
    }

    private suspend fun finish(outcome: SaveOutcome, slot: suspend () -> String?) {
        when (outcome) {
            is SaveOutcome.Failed -> problem = LoadProblem.Failed(outcome.reason, outcome.hasBackup)

            is SaveOutcome.Done -> {
                val to = slot() ?: return
                if (outcome.report.isEmpty()) onOpen(to) else problem = LoadProblem.Dropped(outcome.report, to)
            }
        }
    }

    // One thing at a time: a second tap while a world loads does nothing
    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }
}
