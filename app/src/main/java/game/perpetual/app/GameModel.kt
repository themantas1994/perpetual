package game.perpetual.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import game.perpetual.app.logging.DebugFileResult
import game.perpetual.app.logging.Moment
import game.perpetual.app.logging.writeDebugFile
import game.perpetual.app.screens.newworld.GeneratingWorldMaker
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.session.ThreadedSimSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The running game. It outlives a rotation, and nothing of it outlives the process: the saves do. */
class GameModel(val container: AppContainer) : ViewModel() {
    /** Null if the game's data cannot be read. */
    val session: ThreadedSimSession? = container.tree?.let(container::openSession)
    val maker: WorldMaker? = container.tree?.let { GeneratingWorldMaker(it) }

    /** False until the screens have been shown once in this process. */
    var shown = false

    /** How the last debug file went, until [debugFileSeen]. */
    var debugFile by mutableStateOf<DebugFileResult?>(null)
        private set
    private var moment: Moment? = null

    /** To be called before the file picker opens, which pauses the game. */
    fun debugFileAsked() {
        moment = session?.let(Moment::of)
    }

    fun writeDebugFile(open: () -> OutputStream?) {
        val asked = moment ?: session?.let(Moment::of)
        moment = null
        viewModelScope.launch {
            debugFile = try {
                val time = Instant.now().truncatedTo(ChronoUnit.SECONDS)
                val out = withContext(Dispatchers.IO) { open() }
                out?.use { writeDebugFile(it, container.debugSource(), session, asked, time) } ?: DebugFileResult.FAILED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The provider that the player picked can throw anything
                DebugFileResult.FAILED
            }
        }
    }

    fun debugFileSeen() {
        debugFile = null
    }

    override fun onCleared() {
        session?.close()
    }
}
